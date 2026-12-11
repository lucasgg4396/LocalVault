package com.localvault.crypto;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.security.keystore.UserNotAuthenticatedException;

import com.localvault.util.Bytes;

import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.UnrecoverableKeyException;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * 指纹解锁密钥管理。
 *
 * <p>Android Keystore 中生成不可导出的 AES-256-GCM 密钥，要求每次使用前
 * 通过生物识别认证（auth-per-use），DEK 只在指纹认证成功后由 CryptoObject
 * 解出。设备安全设置变化或新增指纹会令密钥失效，此时回退主密码。</p>
 */
public final class BiometricKeyManager {

    private static final String KEY_ALIAS = "localvault_biometric_dek_v1";
    private static final String PREF = "vault_biometric";
    private static final String K_WRAPPED = "wrapped_dek";
    private static final String K_IV = "dek_iv";

    private final Context context;
    private final SharedPreferences prefs;

    public BiometricKeyManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 设备是否具备可用的指纹硬件与安全锁屏。 */
    public boolean isBiometricAvailable() {
        PackageManager pm = context.getPackageManager();
        if (!pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) {
            return false;
        }
        android.app.KeyguardManager km =
                (android.app.KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) {
            return false;
        }
        if (Build.VERSION.SDK_INT < 28) {
            FingerprintManager fm =
                    (FingerprintManager) context.getSystemService(Context.FINGERPRINT_SERVICE);
            return fm != null && fm.isHardwareDetected() && fm.hasEnrolledFingerprints();
        }
        return true;
    }

    public boolean hasWrapping() {
        return prefs.contains(K_WRAPPED) && prefs.contains(K_IV);
    }

    public byte[] getWrappedDek() {
        String b64 = prefs.getString(K_WRAPPED, null);
        return b64 == null ? null : Bytes.base64Decode(b64);
    }

    public byte[] getIv() {
        String b64 = prefs.getString(K_IV, null);
        return b64 == null ? null : Bytes.base64Decode(b64);
    }

    /** 创建（或重建）绑定指纹的 Keystore 密钥。 */
    public void createKey() throws GeneralSecurityException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        try {
            ks.load(null);
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException("Keystore load failed", e);
        }
        if (ks.containsAlias(KEY_ALIAS)) {
            ks.deleteEntry(KEY_ALIAS);
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
                .setRandomizedEncryptionRequired(true);
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG);
        } else {
            builder.setUserAuthenticationValidityDurationSeconds(-1);
        }
        generator.init(builder.build());
        generator.generateKey();
    }

    private SecretKey getKey() throws GeneralSecurityException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        try {
            ks.load(null);
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException("Keystore load failed", e);
        }
        java.security.Key key = ks.getKey(KEY_ALIAS, null);
        if (!(key instanceof SecretKey)) {
            throw new GeneralSecurityException("Biometric key missing");
        }
        return (SecretKey) key;
    }

    /** 需要指纹认证后才能执行；调用方必须把返回的 Cipher 放入 CryptoObject。 */
    public Cipher beginEncrypt() throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getKey());
        return cipher;
    }

    /** 需要指纹认证后才能执行；IV 使用注册时保存的值。 */
    public Cipher beginDecrypt() throws GeneralSecurityException {
        byte[] iv = getIv();
        if (iv == null) {
            throw new GeneralSecurityException("No biometric wrapping");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, iv));
        return cipher;
    }

    public void storeWrapped(byte[] wrapped, byte[] iv) {
        prefs.edit()
                .putString(K_WRAPPED, Bytes.base64(wrapped))
                .putString(K_IV, Bytes.base64(iv))
                .apply();
    }

    public void clearWrapping() {
        prefs.edit().remove(K_WRAPPED).remove(K_IV).apply();
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS);
            }
        } catch (GeneralSecurityException | java.io.IOException ignored) {
            // 清除失败不影响主密码路径
        }
    }

    public static boolean isKeyInvalidated(Throwable t) {
        Throwable cause = t;
        while (cause != null) {
            if (cause instanceof KeyPermanentlyInvalidatedException
                    || cause instanceof UserNotAuthenticatedException
                    || cause instanceof UnrecoverableKeyException) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}
