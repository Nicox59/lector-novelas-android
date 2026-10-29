package cl.niar.lector;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Settings are backed up, but the encrypted API key is deliberately not. */
final class TranslationPrefs {
 static final String DEFAULT_MODEL="gemini-3.5-flash-lite";
 private static final String ALIAS="novel-reader-gemini";
 final SharedPreferences prefs;
 private final AtomicFile keyFile;
 TranslationPrefs(Context context){prefs=context.getSharedPreferences("translation",Context.MODE_PRIVATE);keyFile=new AtomicFile(new File(context.getNoBackupFilesDir(),"gemini-key.enc"));}
 String mode(){return prefs.getString("mode","auto");}
 String model(){return prefs.getString("model",DEFAULT_MODEL);}
 boolean hasKey(){return keyFile.getBaseFile().exists();}
 void save(String mode,String model){prefs.edit().putString("mode",mode).putString("model",model).apply();}
 boolean galaxyUnavailable(){return android.os.Build.FINGERPRINT.equals(prefs.getString("galaxy_failure_build",""))&&System.currentTimeMillis()-prefs.getLong("galaxy_failure_at",0)<86400000;}
 void galaxyResult(boolean success){if(success)prefs.edit().remove("galaxy_failure_at").remove("galaxy_failure_build").apply();else prefs.edit().putLong("galaxy_failure_at",System.currentTimeMillis()).putString("galaxy_failure_build",android.os.Build.FINGERPRINT).apply();}
 private SecretKey key() throws Exception {
  KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
  if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
  KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
  return generator.generateKey();
 }
 void setApiKey(String value) throws Exception {
  value=value.trim();if(value.length()<20||value.length()>256||value.matches(".*\\s.*"))throw new IllegalArgumentException("La clave no tiene un formato válido.");
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
  byte[] iv=cipher.getIV(),encrypted=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
  byte[] bytes=ByteBuffer.allocate(1+iv.length+encrypted.length).put((byte)iv.length).put(iv).put(encrypted).array();
  FileOutputStream stream=keyFile.startWrite();try{stream.write(bytes);keyFile.finishWrite(stream);}catch(Exception e){keyFile.failWrite(stream);throw e;}
 }
 String apiKey() throws Exception {
  if(!hasKey())throw new IllegalStateException("Configura tu clave de Gemini en Traducción.");
  byte[] bytes=keyFile.readFully();if(bytes.length<30)throw new IllegalStateException("Vuelve a guardar la clave de Gemini.");
  ByteBuffer buffer=ByteBuffer.wrap(bytes);int length=buffer.get()&255;if(length!=12||buffer.remaining()<=length)throw new IllegalStateException("Vuelve a guardar la clave de Gemini.");
  byte[] iv=new byte[length];buffer.get(iv);byte[] encrypted=new byte[buffer.remaining()];buffer.get(encrypted);
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));return new String(cipher.doFinal(encrypted),StandardCharsets.UTF_8);
 }
 void forgetKey(){keyFile.delete();}
}
