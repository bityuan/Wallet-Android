package com.fzm.wallet.sdk.net.security;

import java.security.KeyStore;
import java.security.SecureRandom;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * 接口证书验证
 *
 * [SECURITY] 本类已按安全审计整改：
 * 1. 移除了 "信任任意证书" 的兜底 TrustManager；
 * 2. 主机名校验改为系统默认实现（原来恒返回 true）；
 * 3. 业务侧已不再把它注入 OkHttpClient（见 WalletBaseModule），此处保留仅为兼容旧调用。
 * 请勿再使用 TrustAll 风格的实现，抓包请走 debug buildType + network_security_config 的 debug-overrides。
 */
public class SSLSocketClient {

    private static final X509TrustManager SYSTEM_TRUST_MANAGER = createSystemTrustManager();

    /**
     * 获取系统默认 TrustManager；取不到时直接失败（fail-closed），不降级为信任任意证书。
     */
    private static X509TrustManager createSystemTrustManager() {
        try {
            TrustManagerFactory factory =
                    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init((KeyStore) null);
            for (TrustManager manager : factory.getTrustManagers()) {
                if (manager instanceof X509TrustManager) {
                    return (X509TrustManager) manager;
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("no system trust manager available", e);
        }
        throw new IllegalStateException("no system trust manager available");
    }

    /**
     * 获取这个SSLSocketFactory
     *
     * @return SSLSocketFactory
     */
    public static SSLSocketFactory getSSLSocketFactory() {
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(new KeyManager[0], new TrustManager[]{getTrustManager()}, new SecureRandom());
            return sslContext.getSocketFactory();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 获取X509TrustManager
     *
     * @return X509TrustManager
     */
    public static X509TrustManager getTrustManager() {
        try {
            return new FzmX509TrustManager(null);
        } catch (Exception e) {
            // [SECURITY] 兜底也必须做真实校验，不能退回"信任一切"
            return SYSTEM_TRUST_MANAGER;
        }
    }

    /**
     * 获取HostnameVerifier
     *
     * @return HostnameVerifier
     */
    public static HostnameVerifier getHostnameVerifier() {
        return HttpsURLConnection.getDefaultHostnameVerifier();
    }
}
