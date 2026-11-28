import array, csv, hashlib, importlib.util, io, json, pathlib, tempfile, unittest, zipfile
from unittest.mock import patch
spec=importlib.util.spec_from_file_location('intrabar_fetch',pathlib.Path(__file__).resolve().parents[1]/'scripts/fetch-intrabars.py')
f=importlib.util.module_from_spec(spec);spec.loader.exec_module(f)

class IntrabarValidation(unittest.TestCase):
    def run_fixture(self, missing=None, wrong_checksum=False):
        out=io.StringIO();writer=csv.writer(out)
        for i in range(60):
            if i==missing:continue
            # First second has zero trades and an unrelated carry-forward price.
            p='90.00' if i==0 else '100.00'
            writer.writerow([f.START+i*1000,p,p,p,p,'0',f.START+i*1000+999,'0',0 if i==0 else 1,'0','0','0'])
        zipped=io.BytesIO()
        with zipfile.ZipFile(zipped,'w') as z:z.writestr('data.csv',out.getvalue())
        raw=zipped.getvalue();checksum='bad' if wrong_checksum else hashlib.sha256(raw).hexdigest()
        def request(url):return checksum.encode() if url.endswith('.CHECKSUM') else raw
        with tempfile.TemporaryDirectory() as directory, patch.object(f,'OUT',pathlib.Path(directory)),patch.object(f,'PRICES',array.array('i',[10000]*4)),patch.object(f,'request',request):
            return f.process(('fixture','daily',f.START,f.START+60000))
    def test_carry_forward_is_not_a_trade(self):
        result=self.run_fixture();self.assertEqual(result['chunks'][0]['verifiedMinutes'],1);self.assertEqual(result['chunks'][0]['invalidMinutes'],[])
    def test_missing_second_blocks_entire_minute(self):
        result=self.run_fixture(missing=12);self.assertEqual(result['chunks'][0]['verifiedMinutes'],0);self.assertEqual(result['chunks'][0]['invalidMinutes'],[f.START])
    def test_bad_archive_checksum_never_publishes(self):
        result=self.run_fixture(wrong_checksum=True);self.assertEqual(result['chunks'],[]);self.assertIn('checksum mismatch',result['unavailable'][0]['reason'])
if __name__=='__main__':unittest.main()

class SecondApiRecovery(unittest.TestCase):
    def test_recovery_requires_all_sixty_seconds(self):
        spec=importlib.util.spec_from_file_location('intrabar_repair',pathlib.Path(__file__).resolve().parents[1]/'scripts/repair-intrabars.py')
        r=importlib.util.module_from_spec(spec);spec.loader.exec_module(r)
        with tempfile.TemporaryDirectory() as directory,patch.object(r,'CACHE',pathlib.Path(directory)),patch.object(r.f,'request',lambda url:b'[]'):
            with self.assertRaisesRegex(ValueError,'coverage incomplete'):r.recover_seconds(r.f.START)
