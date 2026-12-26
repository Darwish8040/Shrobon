from pathlib import Path
import hashlib,json,struct,zlib,tarfile,io
import requests
ROOT=Path(__file__).resolve().parents[2]
DEST=ROOT/'build/voice-evaluation'
DEST.mkdir(parents=True,exist_ok=True)
def get(url,headers=None):
    request = requests.Session().get
    response=request(url,headers=headers,timeout=90)
    response.raise_for_status()
    if headers and response.status_code!=206:raise RuntimeError('Server must support byte ranges')
    return response.content
fixtures=json.loads((Path(__file__).parent/'fixtures.json').read_text())
for name in ['5703-47212-0000','3436-172162-0000','198-209-0000']:
    for ext in ['ogg','txt']:
        target=DEST/(name+'.'+ext)
        if not target.exists():target.write_bytes(get('https://librosa.org/data/audio/'+target.name))
if any(not (DEST/f['file']).exists() for f in fixtures if f['language']=='Bengali'):
    archive='https://openslr.trmal.net/resources/53/asr_bengali_0.zip'
    data=get(archive,{'Range':'bytes=15839532-17839531'})
    offset=data.find(b'PK\x03\x04')
    wanted={f['member']:f['file'] for f in fixtures if f['language']=='Bengali'}
    while offset>=0 and offset+30<len(data):
        h=struct.unpack_from('<IHHHHHIIIHH',data,offset)
        if h[0]!=67324752:break
        name=data[offset+30:offset+30+h[-2]].decode()
        start=offset+30+h[-2]+h[-1];end=start+h[7]
        if end>len(data):break
        raw=data[start:end]
        if name in wanted:
            if h[3]==8:raw=zlib.decompress(raw,-15)
            (DEST/wanted[name]).write_bytes(raw)
        offset=end
for fixture in fixtures:
    if fixture['language']=='English' and not (DEST/fixture['file']).exists():
        data=get(fixture['url'],{'Range':'bytes=0-8388607'})
        with tarfile.open(fileobj=io.BytesIO(data),mode='r|gz') as archive:
            for entry in archive:
                if entry.name==fixture['member']:
                    (DEST/fixture['file']).write_bytes(archive.extractfile(entry).read())
                    break
for name,target in [('1-18527-A-44.wav','engine.wav'),('1-17367-A-10.wav','rain.wav')]:
    if not (DEST/target).exists():
        (DEST/target).write_bytes(get('https://raw.githubusercontent.com/karoldvl/ESC-50/master/audio/'+name))
for f in fixtures+json.loads((Path(__file__).parent/'noise-fixtures.json').read_text()):
    if hashlib.sha256((DEST/f['file']).read_bytes()).hexdigest()!=f['sha256']:
        raise RuntimeError('Fixture integrity mismatch: '+f['file'])
print('Fixture hashes verified; see README.md and fixtures.json for attribution.')
