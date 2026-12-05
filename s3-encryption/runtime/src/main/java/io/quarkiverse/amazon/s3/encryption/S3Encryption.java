package io.quarkiverse.amazon.s3.encryption;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import jakarta.inject.Qualifier;

/** Selects an encrypting client when injecting an S3 SDK interface. */
@Qualifier
@Retention(RetentionPolicy.RUNTIME)
public @interface S3Encryption {
}
