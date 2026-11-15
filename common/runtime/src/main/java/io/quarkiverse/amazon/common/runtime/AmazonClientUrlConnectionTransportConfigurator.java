package io.quarkiverse.amazon.common.runtime;

import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.TlsTrustManagersProvider;
import software.amazon.awssdk.http.urlconnection.ProxyConfiguration;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;

public class AmazonClientUrlConnectionTransportConfigurator extends AbstractAmazonClientTransportConfigurator {

    @SuppressWarnings("rawtypes")
    @Override
    public SdkHttpClient.Builder configureSync(String clientName, SyncHttpClientConfig syncConfig) {
        validateTlsKeyManagersProvider(clientName, syncConfig.tlsKeyManagersProvider(), "sync");
        validateTlsTrustManagersProvider(clientName, syncConfig.tlsTrustManagersProvider(), "sync");
        UrlConnectionHttpClient.Builder builder = UrlConnectionHttpClient.builder();
        builder.connectionTimeout(syncConfig.connectionTimeout());
        builder.socketTimeout(syncConfig.socketTimeout());
        var proxy = syncConfig.urlConnection().proxy();
        if (proxy.enabled()) {
            proxy.endpoint().ifPresent(uri -> validateProxyEndpoint(clientName, uri, "sync"));
            ProxyConfiguration.Builder proxyBuilder = ProxyConfiguration.builder();
            proxy.endpoint().ifPresent(proxyBuilder::endpoint);
            proxy.scheme().ifPresent(proxyBuilder::scheme);
            proxy.username().ifPresent(proxyBuilder::username);
            proxy.password().ifPresent(proxyBuilder::password);
            proxy.nonProxyHosts().ifPresent(hosts -> hosts.forEach(proxyBuilder::addNonProxyHost));
            proxy.useSystemPropertyValues().ifPresent(proxyBuilder::useSystemPropertyValues);
            proxy.useEnvironmentVariableValues().ifPresent(proxyBuilder::useEnvironmentVariablesValues);
            builder.proxyConfiguration(proxyBuilder.build());
        }
        builder.tlsKeyManagersProvider(getTlsKeyManagersProvider(syncConfig.tlsKeyManagersProvider()));
        TlsTrustManagersProvider tlsTrustManagerProvider = getTlsTrustManagersProvider(syncConfig.tlsTrustManagersProvider());
        if (tlsTrustManagerProvider != null) {
            builder.tlsTrustManagersProvider(tlsTrustManagerProvider);
        }
        return builder;
    }
}
