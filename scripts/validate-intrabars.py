"""Independently re-read every packed chunk and reconcile every chart minute."""
import hashlib, importlib.util, json, pathlib, gzip
spec=importlib.util.spec_from_file_location('fetch',pathlib.Path(__file__).with_name('fetch-intrabars.py'))
f=importlib.util.module_from_spec(spec);spec.loader.exec_module(f)

def main():
    m=json.loads((f.OUT/'manifest.json').read_text());cursor=f.START;verified=missing=excluded_partial=0;failures=[];partials={t for t,_ in f.META['early_closes']}
    for c in m['chunks']:
        if c['start']!=cursor:raise ValueError('Chunk coverage discontinuity')
        cursor=c['end'];raw=(f.OUT/c['file']).read_bytes()
        if hashlib.sha256(raw).hexdigest()!=c['sha256']:raise ValueError('Chunk checksum mismatch: '+c['file'])
        p=f.unpack(gzip.decompress(raw))
        if len(p)!=(c['end']-c['start'])//10000*4:raise ValueError('Chunk length mismatch')
        valid=0;invalid=[]
        for t in range(c['start'],c['end'],60000):
            at=(t-c['start'])//10000*4;ref=(t-f.START)//60000*4;expected=list(f.PRICES[ref:ref+4]);active=[]
            for j in range(at,at+24,4):
                o,h,l,close=p[j:j+4]
                if not any((o,h,l,close)):continue
                if not 0<l<=min(o,close)<=max(o,close)<=h:raise ValueError('Malformed intrabar')
                active.append(j)
            actual=[p[active[0]],max(p[j+1] for j in active),min(p[j+2] for j in active),p[active[-1]+3]] if active else [0]*4
            if expected[0] and actual==expected:verified+=1;valid+=1
            else:
                invalid.append(t)
                if not expected[0] and not active:missing+=1
                elif t in partials:excluded_partial+=1
                else:failures.append(dict(start=t,expected=expected,actual=actual))
        if valid!=c['verifiedMinutes'] or invalid!=c['invalidMinutes']:raise ValueError('Manifest validation counters disagree: '+c['file'])
    if cursor!=f.END:raise ValueError('Incomplete tail coverage')
    report=dict(checkedChunks=len(m['chunks']),verifiedMinutes=verified,missingChartMinutes=missing,excludedPartialCandles=len(partials),unverifiedExcludedPartials=excluded_partial,invalidChartMinutes=len(failures),failures=failures,passed=not failures and verified+excluded_partial==f.META['rows'] and missing==f.META['missing'])
    (f.ROOT/'reports/intrabar-validation-independent.json').write_text(json.dumps(report,indent=2))
    print(json.dumps(report))
    if not report['passed']:raise SystemExit(1)
if __name__=='__main__':main()
