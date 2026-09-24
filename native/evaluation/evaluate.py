"""Compare public fixtures or a user-supplied file; all audio remains local."""
import argparse, hashlib, json, subprocess, os
from pathlib import Path
import numpy as np
import soundfile as sf
from scipy import signal
from pystoi import stoi

ROOT=Path(__file__).resolve().parents[2]
WORK=ROOT/'build/voice-evaluation'
RUNNER=Path(os.environ.get('SHROBON_EVAL_RUNNER',str(ROOT/'build/native-final/Release/voice_evaluation.exe')))
MODEL=ROOT/'app/src/main/assets/deepfilternet3_onnx_d375b2d8.dfmodel'
SR=48000
MODES=('baseline','gate-neutral','candidate')

def db(x): return float(20*np.log10(max(float(x),1e-12)))
def rms(x): return float(np.sqrt(np.mean(np.square(x,dtype=np.float64)))) if len(x) else 0.
def read(path):
    x,sr=sf.read(path,dtype='float32');x=x.mean(axis=1) if x.ndim>1 else x
    if sr!=SR:x=signal.resample_poly(x,SR//np.gcd(sr,SR),sr//np.gcd(sr,SR))
    return np.asarray(x,dtype=np.float32)

def process(name,x):
    source=WORK/(name+'.f32')
    np.pad(x,(0,SR//2)).astype('<f4').tofile(source)
    outputs={};timings={}
    for mode in MODES:
        target=WORK/(name+'-'+mode+'.f32')
        r=subprocess.run([str(RUNNER),mode,str(ROOT/'app/src/main/assets/gtcrn_502ebfab.onnx' if mode=='candidate' else MODEL),str(source),str(target)],capture_output=True,text=True)
        if r.returncode:raise RuntimeError(f'{mode} exit {r.returncode}: {r.stderr[-1000:]}')
        t=json.loads(r.stdout);timings[mode]=t
        y=np.fromfile(target,dtype='<f4');delay=t['model_delay_samples']+t['adapter_delay_samples']
        y=y[delay:delay+len(x)]
        if len(y)!=len(x) or not np.isfinite(y).all() or abs(y).max()>0.850001:raise AssertionError('invalid output')
        sf.write(WORK/(name+'-'+mode+'.wav'),y,SR,subtype='PCM_24')
        outputs[mode]=y
    return outputs,timings

def user_file(path):
    x=read(path);ys,timing=process('user',x)
    rows=[]
    for i in range(0,len(x),SR):
        row={'start_seconds':i/SR,'raw_rms_dbfs':db(rms(x[i:i+SR]))}
        for mode,y in ys.items():row[mode+'_rms_dbfs']=db(rms(y[i:i+SR]))
        rows.append(row)
    report={'duration_seconds':len(x)/SR,'raw_peak':float(abs(x).max()),'timing':timing,
            'note':'No clean reference; no valid STOI or speech/noise separation score. User labels: ~7s medium voice at 5–10m; ~10s lighter voice at the same distance; ~16s keyboard beside phone.',
            'windows':rows,'peaks':{k:float(abs(y).max()) for k,y in ys.items()}}
    (WORK/'user-analysis.json').write_text(json.dumps(report,indent=2))
    for mode,y in ys.items():
        # Same fixed gain for every file for a useful absolute-level comparison.
        sf.write(WORK/('user-'+mode+'-playback.wav'),y,SR,subtype='PCM_24')
    print(json.dumps({k:v for k,v in report.items() if k not in ('windows','timing')},indent=2))

def corpus(split, selected=None):
    fixtures=json.loads((ROOT/'native/evaluation/fixtures.json').read_text())
    for f in json.loads((ROOT/'native/evaluation/noise-fixtures.json').read_text()):
        if hashlib.sha256((WORK/f['file']).read_bytes()).hexdigest()!=f['sha256']:
            raise AssertionError('noise fixture changed: '+f['file'])
    records=[]
    for fixture in fixtures:
        if fixture['split']!=split or (selected and fixture['id']!=selected):continue
        p=WORK/fixture['file']
        if hashlib.sha256(p.read_bytes()).hexdigest()!=fixture['sha256']:raise AssertionError('fixture changed')
        voice=read(p)[:SR*8];voice=voice/max(rms(voice),1e-9)
        for scenario,level,snr in [('normal',0.06,20),('quiet',0.003,10),('very-quiet',0.00015,20),('reverberant',0.008,5),('competing',0.012,0),('changing-noise',0.01,0)]:
            rng=np.random.default_rng(8040)
            speech=np.pad(voice,(SR,SR))
            if scenario=='reverberant':
                # Reproducible synthetic room impulse response: reflections plus exponential tail.
                ir=np.zeros(SR//2);ir[0]=1
                for t,a in [(0.013,.5),(.027,-.35),(.047,.25),(.089,.2)]:ir[int(t*SR)]=a
                tail=rng.normal(0,.008,len(ir))*np.exp(-np.arange(len(ir))/SR*14)
                ir+=tail;speech=signal.fftconvolve(speech,ir)[:len(speech)]
            speech=speech*level/max(rms(speech[SR:-SR]),1e-9)
            fan=signal.lfilter([.05],[1,-.95],rng.normal(size=len(speech)))
            fan+=.15*np.sin(2*np.pi*120*np.arange(len(speech))/SR)
            if scenario=='competing':noise=np.resize(read(WORK/'3436-172162-0000.ogg'),len(speech))
            elif scenario=='changing-noise':
                noise=np.resize(read(WORK/'engine.wav'),len(speech));noise[len(noise)//2:]*=3
            else:noise=fan
            noise=noise/max(rms(noise),1e-9)*level*10**(-snr/20)
            mix=(speech+noise).astype('float32')
            name=fixture['id']+'-'+scenario
            ys,timing=process(name,mix)
            clean=speech.astype('float32');sf.write(WORK/(name+'-reference.wav'),clean,SR,subtype='PCM_24')
            sf.write(WORK/(name+'-input.wav'),mix,SR,subtype='PCM_24')
            # Relative energy mask is reference-only, never used by the runtime.
            energy=np.sqrt(np.mean(np.pad(clean,(0,(-len(clean))%480)).reshape(-1,480)**2,axis=1))
            active=energy>max(energy)*.03
            edges=active & (~np.roll(active,1)|~np.roll(active,-1))
            # Include 30 ms around starts/ends to avoid measuring one arbitrary sample.
            edges=np.convolve(edges.astype(int),np.ones(3,dtype=int),mode='same')>0
            mask=np.repeat(edges,480)[:len(clean)] & (abs(clean)>1e-9)
            norm=clean[SR:-SR]
            for mode,y in ys.items():
                score=stoi(norm,y[SR:-SR],SR,extended=False)
                extended=stoi(norm,y[SR:-SR],SR,extended=True)
                # Least-squares reference projection measures retained coherent speech, not just louder noise.
                projected=float(np.dot(clean[mask].astype(float),y[mask])/max(np.dot(clean[mask].astype(float),clean[mask]),1e-15))
                records.append({'fixture':fixture['id'],'language':fixture['language'],'scenario':scenario,'mode':mode,
                    'stoi':float(score),'estoi':float(extended),'edge_projection_db':db(abs(projected)),
                    'edge_relative_db':db(abs(projected))-db(abs(float(np.dot(clean.astype(float),y)/max(np.dot(clean.astype(float),clean),1e-15)))),
                    'noise_only_dbfs':db(rms(y[int(.4*SR):int(.9*SR)])),
                    'end_noise_dbfs':db(rms(y[-int(.5*SR):])),
                    'peak':float(abs(y).max()),'timing':timing[mode]})
            print(name,'done',flush=True)
    (WORK/(split+'-results.json')).write_text(json.dumps(records,indent=2))

if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('--user');parser.add_argument('--fixture');parser.add_argument('--split',choices=['tuning','held-out'])
    args=parser.parse_args();WORK.mkdir(parents=True,exist_ok=True)
    if args.user:user_file(args.user)
    if args.split:corpus(args.split,args.fixture)
