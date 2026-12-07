from pathlib import Path
import tempfile,shutil,subprocess,unittest
ROOT=Path(__file__).resolve().parents[1]
@unittest.skipUnless(shutil.which('javac') and shutil.which('java'),'JDK required')
class BridgeTlsTests(unittest.TestCase):
 def test_pins_before_credentials_and_legacy_model_gate(self):
  harness='''package local.tv.hue;public class TlsHarness {
 static void deny(String expected,String actual,boolean pub)throws Exception {try{BridgeTlsPolicy.verify(expected,actual,pub);throw new AssertionError("unsafe trust accepted");}catch(java.security.cert.CertificateException correct){}}
 public static void main(String[]args)throws Exception{
 String a="a".repeat(64),b="b".repeat(64);
 BridgeTlsPolicy.verify("",a,true);BridgeTlsPolicy.verify(a,a,false);
 deny("",a,false);deny(a,b,false);deny(a,b,true);deny("","bad",true);
 try{BridgeTlsPolicy.verify(a,b,true);throw new AssertionError("changed pin accepted");}
 catch(BridgeTlsPolicy.CertificateChanged mismatch){
  Throwable wrapped=new javax.net.ssl.SSLHandshakeException("test").initCause(mismatch);
  BridgeTlsPolicy.CertificateChanged recorded=BridgeTlsPolicy.certificateChange(wrapped);
  if(recorded==null||!a.equals(recorded.previous)||!b.equals(recorded.replacement))throw new AssertionError("pin mismatch lost");
 }
 if(BridgeTlsPolicy.certificateChange(new java.security.cert.CertificateExpiredException())!=null)throw new AssertionError("expired certificate can be replaced");
 String mac="fc268c30055d",id="fc268cfffe30055d";
 if(!BridgeTlsPolicy.sameBridge(mac,id,"BSB003",mac,id,"BSB003"))throw new AssertionError("same bridge rejected");
 if(BridgeTlsPolicy.sameBridge(mac,id,"BSB003","001788b4a2ac",id,"BSB003")
     || BridgeTlsPolicy.sameBridge(mac,id,"BSB003",mac,"other","BSB003")
     || BridgeTlsPolicy.sameBridge(mac,id,"BSB003",mac,id,"BSB002"))
  throw new AssertionError("different bridge accepted");
 if(!BridgeTlsPolicy.legacyModel("BSB002"))throw new AssertionError();
 for(String model:new String[]{"BSB001","BSB003","unknown",""})if(BridgeTlsPolicy.legacyModel(model))throw new AssertionError("HTTP accepted for unknown model");
 }}'''
  with tempfile.TemporaryDirectory() as tmp:
   p=Path(tmp);shutil.copy(ROOT/'src/local/tv/hue/BridgeTlsPolicy.java',p/'BridgeTlsPolicy.java');(p/'TlsHarness.java').write_text(harness)
   subprocess.run(['javac','-d',str(p/'classes'),*map(str,p.glob('*.java'))],check=True,capture_output=True)
   subprocess.run(['java','-cp',str(p/'classes'),'local.tv.hue.TlsHarness'],check=True,capture_output=True)
