package local.tv.hue;
import java.security.cert.CertificateException;
final class BridgeTlsPolicy {
 static final class CertificateChanged extends CertificateException {
  final String previous,replacement;
  java.security.cert.X509Certificate certificate;
  CertificateChanged(String previous,String replacement){
   super("Bridge certificate changed");
   this.previous=previous;this.replacement=replacement;
  }
 }
 static void verify(String expected,String actual,boolean publicConfig)throws CertificateException{
  if(actual==null||!actual.matches("[a-f0-9]{64}"))throw new CertificateException("Invalid certificate fingerprint");
  if(expected.isEmpty()){if(!publicConfig)throw new CertificateException("Certificate trust not approved");}
  else if(!expected.equals(actual))throw new CertificateChanged(expected,actual);
 }
 static CertificateChanged certificateChange(Throwable error){
  for(Throwable cause=error;cause!=null;cause=cause.getCause()){
   if(cause instanceof CertificateChanged)return (CertificateChanged)cause;
  }
  return null;
 }
 static boolean sameBridge(String expectedMac,String expectedId,String expectedModel,
                           String actualMac,String actualId,String actualModel){
  return expectedMac.matches("[0-9a-f]{12}")&&expectedMac.equals(actualMac)
      &&(expectedId.isEmpty()||expectedId.equals(actualId))
      &&(expectedModel.isEmpty()||expectedModel.equals(actualModel));
 }
 static boolean legacyModel(String model){return "BSB002".equals(model);}
}
