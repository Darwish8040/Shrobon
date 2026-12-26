"""Host-only GTCRN comparison using the official streaming ONNX artifact."""
import json,time,hashlib
from pathlib import Path
import numpy as np
import soundfile as sf
import onnxruntime as ort
from scipy import signal
from pystoi import stoi
ROOT=Path(__file__).resolve().parents[2];WORK=ROOT/'build/voice-evaluation'
MODEL=WORK/'gtcrn_simple.onnx'
assert hashlib.sha256(MODEL.read_bytes()).hexdigest()=='b4718df6228e7bdf1a8a435cf98f838636eb2fd331acabf86ba87c5192ebcb87'
options=ort.SessionOptions();options.intra_op_num_threads=1;options.inter_op_num_threads=1
session=ort.InferenceSession(str(MODEL),sess_options=options,providers=['CPUExecutionProvider'])
window=np.sqrt(signal.windows.hann(512,sym=False)).astype('float32')
def process(x,sr):
    x=signal.resample_poly(x,16000//np.gcd(sr,16000),sr//np.gcd(sr,16000)).astype('float32')
    original_length=len(x);padded=np.pad(x,(256,512),mode='reflect')
    result=np.zeros(len(padded));weights=np.zeros(len(padded))
    conv=np.zeros([2,1,16,16,33],dtype='float32');tra=np.zeros([2,3,1,1,16],dtype='float32');inter=np.zeros([2,1,33,16],dtype='float32')
    times=[]
    for offset in range(0,len(padded)-511,256):
        spec=np.fft.rfft(padded[offset:offset+512]*window)
        inp=np.stack([spec.real,spec.imag],axis=-1)[None,:,None,:].astype('float32')
        start=time.perf_counter_ns()
        out,conv,tra,inter=session.run(None,{'mix':inp,'conv_cache':conv,'tra_cache':tra,'inter_cache':inter})
        times.append((time.perf_counter_ns()-start)/1000)
        spectrum=out[0,:,0,0]+1j*out[0,:,0,1]
        result[offset:offset+512]+=np.fft.irfft(spectrum,512)*window
        weights[offset:offset+512]+=window**2
    y=(result/np.maximum(weights,1e-8))[256:256+original_length]
    assert np.isfinite(y).all()
    return y,{'mean_frame_us':float(np.mean(times)),'p95_frame_us':float(np.quantile(times,.95)),'hop_ms':16}
rows=[]
for p in sorted(WORK.glob('*-reference.wav')):
    clean,sr=sf.read(p);mix,_=sf.read(p.with_name(p.name.replace('-reference.wav','-input.wav')))
    y,t=process(mix,sr);ref=signal.resample_poly(clean,1,3)
    rows.append({'name':p.stem.replace('-reference',''),'stoi':float(stoi(ref[16000:-16000],y[16000:-16000],16000)),
                 'estoi':float(stoi(ref[16000:-16000],y[16000:-16000],16000,extended=True)),**t})
    sf.write(p.with_name(p.name.replace('-reference.wav','-gtcrn.wav')),np.clip(y,-.85,.85),16000,subtype='PCM_24')
x,sr=sf.read(WORK/'user-raw.wav');y,t=process(x,sr)
sf.write(WORK/'user-gtcrn.wav',np.clip(y,-.85,.85),16000,subtype='PCM_24')
report={'provenance':json.loads((WORK/'gtcrn-provenance.json').read_text()),'user_timing':t,'corpus':rows,
        'limitations':'Model-only at 16 kHz; host preprocessing uses centered STFT. Not an Android latency test or equivalent full hearing pipeline.'}
(WORK/'gtcrn-results.json').write_text(json.dumps(report,indent=2))
print('GTCRN processed local recording and',len(rows),'corpus conditions; mean user frame us:',round(t['mean_frame_us'],1))
