import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
public class MediaCheck{
 public static void main(String[] args)throws Exception{
  KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);
  KeyPair pair=gen.generateKeyPair();
  System.out.println("TEST_PUBLIC="+Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
  Scanner data=new Scanner(System.in);
  byte[] wrapped=Base64.getDecoder().decode(data.next());
  byte[] iv=Base64.getDecoder().decode(data.next());
  byte[] body=Base64.getDecoder().decode(data.next());
  Cipher rsa=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
  rsa.init(Cipher.DECRYPT_MODE,pair.getPrivate(),new OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA256,PSource.PSpecified.DEFAULT));
  Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
  aes.init(Cipher.DECRYPT_MODE,new SecretKeySpec(rsa.doFinal(wrapped),"AES"),new GCMParameterSpec(128,iv));
  aes.updateAAD("manify:episode:9".getBytes(StandardCharsets.UTF_8));
  if(!"{\"sample\":true}".equals(new String(aes.doFinal(body),StandardCharsets.UTF_8)))throw new AssertionError();
  System.out.println("PASS Android media protocol fixture");
 }
}
