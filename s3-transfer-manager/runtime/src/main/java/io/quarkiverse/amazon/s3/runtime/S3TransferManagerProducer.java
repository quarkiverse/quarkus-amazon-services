package io.quarkiverse.amazon.s3.runtime;

import jakarta.annotation.PreDestroy;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Reserve;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.transfer.s3.S3TransferManager;

@ApplicationScoped
public class S3TransferManagerProducer {

    private final S3TransferManager transferManagerWithAsyncClient;

    S3TransferManagerProducer(Instance<S3AsyncClient> asyncClientInstance, S3TransferManagerConfig config) {
        this.transferManagerWithAsyncClient = asyncClientInstance.isResolvable() ? config
                .configure(S3TransferManager.builder(), ClientUtil.DEFAULT_CLIENT_NAME)
                .s3Client(asyncClientInstance.get()).build() : null;
    }

    @Reserve
    @Priority(0)
    @Produces
    @ApplicationScoped
    public S3TransferManager client() {
        if (transferManagerWithAsyncClient == null) {
            throw new IllegalStateException("The S3AsyncClient is required but has not been detected/configured.");
        }
        return transferManagerWithAsyncClient;
    }

    @PreDestroy
    public void destroy() {
        if (transferManagerWithAsyncClient != null) {
            transferManagerWithAsyncClient.close();
        }
    }
}
