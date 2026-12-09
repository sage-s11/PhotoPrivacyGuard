package com.photoprivacy.guard;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Prefs {
    static final String[] ROUTES={"WhatsApp","Telegram","Signal","Gmail"};
    static final String[] PACKAGES={"com.whatsapp","org.telegram.messenger","org.thoughtcrime.securesms","com.google.android.gm"};
    static final String[] ALIASES={"WhatsAppShare","TelegramShare","SignalShare","GmailShare"};
    static final String[] POLICIES={"Verified images only","Enabled text tools + images","Review before forwarding"};
    static final String KEY="privacy_dictionary_v2";
    final SharedPreferences p;
    Prefs(Context c){p=c.getSharedPreferences("privacy_v2",Context.MODE_PRIVATE);}
    boolean autoMedia(){return p.getBoolean("auto_media",true);}
    boolean silent(){return p.getBoolean("silent",true);}
    boolean secure(){return p.getBoolean("secure_screen",false);}
    java.util.Set<String> trees(){java.util.Set<String> a=new java.util.LinkedHashSet<>(p.getStringSet("trees",java.util.Collections.emptySet()));String old=p.getString("tree","");if(!old.isEmpty())a.add(old);return a;}
    boolean diag(){return p.getBoolean("diagnostics",false);} boolean india(){return p.getBoolean("india",false);}
    int policy(int route){return p.getInt("policy_"+route,route<0?2:0);}
    Sanitizer.Rules rules(int route)throws Exception{boolean text=policy(route)!=0;return new Sanitizer.Rules(text&&diag(),india(),dictionary());}
    private SecretKey key()throws Exception{KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);if(store.containsAlias(KEY))return (SecretKey)store.getKey(KEY,null);KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");gen.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return gen.generateKey();}
    String[] dictionary()throws Exception{String value=p.getString("dict","");if(value.isEmpty())return new String[0];byte[] b=Base64.decode(value,Base64.NO_WRAP);if(b.length<29)throw new SecurityException("Invalid dictionary");Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,b,0,12));return new String(c.doFinal(b,12,b.length-12),StandardCharsets.UTF_8).split("\\n");}
    void saveDictionary(String value)throws Exception{StringBuilder normalized=new StringBuilder();int count=0;for(String s:value.split("\\r?\\n")){s=s.trim();if(s.isEmpty())continue;if(s.length()<3||s.length()>128||++count>20)throw new IllegalArgumentException("Use up to 20 terms, 3–128 characters each");if(normalized.length()>0)normalized.append('\n');normalized.append(s);}if(count==0){clearDictionary();return;}Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());byte[] enc=c.doFinal(normalized.toString().getBytes(StandardCharsets.UTF_8));byte[] iv=c.getIV();if(iv.length!=12)throw new SecurityException("Unexpected IV length");byte[] out=new byte[iv.length+enc.length];System.arraycopy(iv,0,out,0,iv.length);System.arraycopy(enc,0,out,iv.length,enc.length);if(!p.edit().putString("dict",Base64.encodeToString(out,Base64.NO_WRAP)).commit())throw new IllegalStateException("Could not save dictionary");}
    void clearDictionary()throws Exception{if(!p.edit().remove("dict").commit())throw new IllegalStateException("Could not clear dictionary");KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(KEY);}
}
