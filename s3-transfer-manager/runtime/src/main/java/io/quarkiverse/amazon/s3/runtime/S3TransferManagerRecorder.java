package io.quarkiverse.amazon.s3.runtime;

import java.lang.annotation.Annotation;
import java.util.ArrayList;

import org.eclipse.microprofile.config.ConfigProvider;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import io.smallrye.config.SmallRyeConfig;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.transfer.s3.S3TransferManager;

/**
 * Builds a transfer manager on top of the injected S3 async client of the same name.
 */
public class S3TransferManagerRecorder implements BeanCreator<S3TransferManager> {

    /** The name of the client. */
    public static final String CLIENT_NAME = "clientName";
    /** Whether the transfer manager uses the CRT-based S3 client. */
    public static final String CRT = "crt";

    @Override
    public S3TransferManager create(SyntheticCreationalContext<S3TransferManager> context) {
        String clientName = (String) context.getParams().get(CLIENT_NAME);
        boolean crt = (Boolean) context.getParams().get(CRT);
        var qualifiers = new ArrayList<Annotation>();
        qualifiers.add(new S3ClientRoute.Literal(clientName, crt));
        if (!ClientUtil.isDefaultClient(clientName)) {
            qualifiers.add(new AmazonClient.AmazonClientLiteral(clientName));
        }
        if (crt) {
            qualifiers.add(S3Crt.Literal.INSTANCE);
        }
        S3TransferManagerConfig config = ConfigProvider.getConfig().unwrap(SmallRyeConfig.class)
                .getConfigMapping(S3TransferManagerConfig.class);
        return config.configure(S3TransferManager.builder(), clientName)
                .s3Client(context.getInjectedReference(S3AsyncClient.class, qualifiers.toArray(Annotation[]::new)))
                .build();
    }
}
