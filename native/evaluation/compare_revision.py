"""Compare the current app path with cached previous outputs; all audio stays local."""
import argparse, json, subprocess
from pathlib import Path
import numpy as np
import soundfile as sf
from pystoi import stoi
from evaluate import WORK, ROOT, RUNNER, SR, rms, db, read

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--previous-suffix', default='candidate')
parser.add_argument('--output-suffix', default='feedback')
parser.add_argument('--previous-user', default='before-feedback/user-gtcrn-app.wav')
args = parser.parse_args()
rows=[]
fixtures=json.loads((ROOT/'native/evaluation/fixtures.json').read_text())
for fixture in fixtures:
    if fixture['split'] not in ('tuning','held-out'): continue
    for scenario in ('normal','quiet','very-quiet','reverberant','competing','changing-noise'):
        name=fixture['id']+'-'+scenario
        source=WORK/(name+'.f32')
        reference=WORK/(name+'-reference.wav')
        previous=WORK/(name+'-'+args.previous_suffix+'.wav')
        if not all(p.exists() for p in (source,reference,previous)):continue
        target=WORK/(name+'-'+args.output_suffix+'.f32')
        result=subprocess.run([str(RUNNER),'candidate',str(ROOT/'app/src/main/assets/gtcrn_502ebfab.onnx'),str(source),str(target)],capture_output=True,text=True,check=True)
        timing=json.loads(result.stdout)
        delay=timing['model_delay_samples']+timing['adapter_delay_samples']
        clean=read(reference);old=read(previous)
        y=np.fromfile(target,dtype='<f4')[delay:delay+len(clean)]
        assert len(y)==len(clean) and np.isfinite(y).all() and max(abs(y))<=.850001
        sf.write(WORK/(name+'-'+args.output_suffix+'.wav'),y,SR,subtype='PCM_24')
        row={'fixture':fixture['id'],'language':fixture['language'],'scenario':scenario,'timing':timing}
        for label,z in [('before',old),('after',y)]:
            row[label]={'stoi':float(stoi(clean[SR:-SR],z[SR:-SR],SR)), 'estoi':float(stoi(clean[SR:-SR],z[SR:-SR],SR,extended=True)),
              'speech_rms_dbfs':db(rms(z[SR:-SR])), 'noise_start_dbfs':db(rms(z[int(.4*SR):int(.9*SR)])), 'noise_end_dbfs':db(rms(z[-int(.5*SR):])), 'peak':float(max(abs(z))), 'limited_samples':int(sum(abs(z)>=.84999))}
        rows.append(row)
    print(fixture['id'],'done',flush=True)
(WORK/(args.output_suffix+'-comparison.json')).write_text(json.dumps(rows,indent=2))
source=WORK/'user.f32';target=WORK/('user-'+args.output_suffix+'.f32')
r=subprocess.run([str(RUNNER),'candidate',str(ROOT/'app/src/main/assets/gtcrn_502ebfab.onnx'),str(source),str(target)],capture_output=True,text=True,check=True)
timing=json.loads(r.stdout);delay=timing['model_delay_samples']+timing['adapter_delay_samples']
old=read(WORK/args.previous_user)
y=np.fromfile(target,dtype='<f4')[delay:delay+len(old)]
assert len(y)==len(old) and np.isfinite(y).all() and max(abs(y))<=.850001
sf.write(WORK/('user-'+args.output_suffix+'.wav'),y,SR,subtype='PCM_24')
sf.write(WORK/('user-distant-'+args.output_suffix+'.wav'),y[6*SR:12*SR],SR,subtype='PCM_24')
u={'timing':timing,'peak':float(max(abs(y))),'limited_samples':int(sum(abs(y)>=.84999)), 'windows':[]}
for a,b in [(6,9),(9,12),(15,18)]:
    u['windows'].append({'seconds':[a,b],'before_dbfs':db(rms(old[a*SR:b*SR])),'after_dbfs':db(rms(y[a*SR:b*SR]))})
(WORK/('user-'+args.output_suffix+'-analysis.json')).write_text(json.dumps(u,indent=2))
print(json.dumps(u),flush=True)
