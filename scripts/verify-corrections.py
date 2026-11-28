"""Verify applied values, volume, audit hashes and every original backup."""
import array,gzip,hashlib,importlib.util,json,pathlib,sys
spec=importlib.util.spec_from_file_location('fetch',pathlib.Path(__file__).with_name('fetch-intrabars.py'))
f=importlib.util.module_from_spec(spec);spec.loader.exec_module(f)
a=json.loads((f.H/'candle-corrections.json').read_text());vol=array.array('d');vol.frombytes(gzip.decompress((f.H/'volume-sats.dat').read_bytes()))
if sys.byteorder!='little':vol.byteswap()
for c in a['corrections']:
    i=(c['start']-f.START)//60000
    assert list(f.PRICES[i*4:i*4+4])==c['proposedOHLC']
    assert int(vol[i])==c['proposedVolumeSats']
latest={};backups=0
for revision in a.get('revisions',[a]):
    for file in revision['files']:
        original=f.ROOT/revision['backup']/file['file']
        assert hashlib.sha256(original.read_bytes()).hexdigest()==file['originalSha256']
        latest[file['file']]=file['correctedSha256'];backups+=1
for path,digest in latest.items():assert hashlib.sha256((f.ROOT/path).read_bytes()).hexdigest()==digest
assert f.META['corrections']['count']==len(a['corrections'])
report=dict(passed=True,correctedMinutes=len(a['corrections']),verifiedBackupFiles=backups,verifiedCurrentFiles=len(latest))
(f.ROOT/'reports/correction-validation.json').write_text(json.dumps(report,indent=2));print(json.dumps(report))
