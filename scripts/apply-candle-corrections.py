"""Apply user-approved, independently agreed corrections; retain byte-for-byte backups."""
import array, datetime, gzip, hashlib, importlib.util, json, pathlib, shutil, sys
spec=importlib.util.spec_from_file_location('fetch',pathlib.Path(__file__).with_name('fetch-intrabars.py'))
f=importlib.util.module_from_spec(spec);spec.loader.exec_module(f)

def main():
    proposal_path=pathlib.Path(sys.argv[1]) if len(sys.argv)>1 else f.ROOT/'reports/proposed-candle-corrections.json'
    proposals=json.loads(proposal_path.read_text())
    audit_path=f.H/'candle-corrections.json'
    prior_audit=json.loads(audit_path.read_text()) if audit_path.exists() else None
    already={p['start'] for p in prior_audit['corrections']} if prior_audit else set()
    approved=[p for p in proposals if p.get('agreement') and p['start'] not in already]
    if not approved:raise ValueError('No new independently agreed corrections')
    prices=f.PRICES
    volumes=array.array('d');volumes.frombytes(gzip.decompress((f.H/'volume-sats.dat').read_bytes()))
    if sys.byteorder!='little':volumes.byteswap()
    for p in approved:
        at=(p['start']-f.START)//60000
        if list(prices[at*4:at*4+4])!=p['originalOHLC'] or int(volumes[at])!=p['originalVolumeSats']:raise ValueError('Snapshot changed since proposal')
        prices[at*4:at*4+4]=array.array('i',p['proposedOHLC']);volumes[at]=p['proposedVolumeSats']
    staged={};offset=0
    for name,count in json.loads((f.H/'manifest.json').read_text()):
        if any(offset<=(p['start']-f.START)//60000<offset+count for p in approved):
            block=prices[offset*4:(offset+count)*4];delta=array.array('i');previous=[0]*4
            for i,v in enumerate(block):delta.append(v-previous[i%4]);previous[i%4]=v
            staged[f.H/name]=gzip.compress(f.packed(delta),mtime=0)
        offset+=count
    tail=json.loads((f.H/'tail.json').read_text())
    if any((p['start']-f.START)//60000>=offset for p in approved):
        for row in tail:row[1:]=list(prices[row[0]*4:row[0]*4+4])
        staged[f.H/'tail.json']=json.dumps(tail,separators=(',',':')).encode()
    if sys.byteorder!='little':volumes.byteswap()
    staged[f.H/'volume-sats.dat']=gzip.compress(volumes.tobytes(),mtime=0)
    if sys.byteorder!='little':volumes.byteswap()
    hourly=json.loads((f.ROOT/'dist/hourly.json').read_text());hours={p['start']//3600000*3600000 for p in approved}
    for row in hourly:
        if row[0] not in hours:continue
        a=(row[0]-f.START)//60000;b=min(a+60,len(prices)//4);active=[i for i in range(a,b) if prices[i*4]]
        row[1:]=[prices[active[0]*4]/100,max(prices[i*4+1] for i in active)/100,min(prices[i*4+2] for i in active)/100,prices[active[-1]*4+3]/100,round(sum(volumes[i] for i in active)/1e8,8),len(active)]
    staged[f.ROOT/'dist/hourly.json']=json.dumps(hourly,separators=(',',':')).encode()
    now=datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    meta=json.loads((f.ROOT/'dist/coverage.json').read_text())
    corrected={p['start']:p for p in approved}
    meta['early_closes']=[x for x in meta['early_closes'] if x[0] not in corrected]
    meta['early_closes']+= [[p['start'],p['sourceClose']] for p in approved if p['sourceClose']<p['start']+59999]
    meta['early_closes'].sort()
    meta['corrections']=dict(count=len(already)+len(approved),audit='history/candle-corrections.json',appliedAt=now)
    staged[f.ROOT/'dist/coverage.json']=json.dumps(meta,separators=(',',':')).encode()
    backup=f.ROOT/'.backups'/('candles-'+now);files=[]
    for path,data in staged.items():
        relative=path.relative_to(f.ROOT);copy=backup/relative;copy.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(path,copy)
        files.append(dict(file=str(relative),originalSha256=hashlib.sha256(path.read_bytes()).hexdigest(),correctedSha256=hashlib.sha256(data).hexdigest()))
    audit=dict(appliedAt=now,authorization='User approved correcting candles with an audit trail',backup=str(backup.relative_to(f.ROOT)),files=files,corrections=[{**p,'applied':True} for p in approved])
    if prior_audit:
        prior_revisions=prior_audit.get('revisions',[{k:prior_audit[k] for k in ['appliedAt','backup','files']}])
        audit['revisions']=prior_revisions+[{k:audit[k] for k in ['appliedAt','backup','files']}]
        audit['corrections']=prior_audit['corrections']+audit['corrections']
    # Every original file is backed up before the first replacement.
    for path,data in staged.items():
        temp=path.with_name(path.name+'.corrected');temp.write_bytes(data);temp.replace(path)
    audit_path.write_text(json.dumps(audit,indent=2));(f.ROOT/'reports/applied-candle-corrections.json').write_text(json.dumps(audit,indent=2))
    print('Applied',len(approved),'corrections; originals retained in',backup)
if __name__=='__main__':main()
