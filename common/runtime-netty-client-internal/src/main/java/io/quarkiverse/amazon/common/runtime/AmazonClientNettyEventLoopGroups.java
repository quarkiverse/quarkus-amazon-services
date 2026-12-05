package io.quarkiverse.amazon.common.runtime;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import software.amazon.awssdk.http.nio.netty.SdkEventLoopGroup;
import software.amazon.awssdk.utils.ThreadFactoryBuilder;

/**
 * The event loop groups shared by the Netty transports of all extensions.
 * Clients with the same event loop settings share one group instead of each spawning its own pool.
 */
public final class AmazonClientNettyEventLoopGroups {

    private final Map<EventLoopKey, SdkEventLoopGroup> groups = new HashMap<>();

    private record EventLoopKey(OptionalInt numberOfThreads, Optional<String> threadNamePrefix) {
    }

    public synchronized SdkEventLoopGroup get(OptionalInt numberOfThreads, Optional<String> threadNamePrefix) {
        return groups.computeIfAbsent(new EventLoopKey(numberOfThreads, threadNamePrefix), key -> {
            SdkEventLoopGroup.Builder eventLoopBuilder = SdkEventLoopGroup.builder();
            numberOfThreads.ifPresent(eventLoopBuilder::numberOfThreads);
            threadNamePrefix.ifPresent(prefix -> eventLoopBuilder.threadFactory(
                    new ThreadFactoryBuilder().threadNamePrefix(prefix).build()));
            return eventLoopBuilder.build();
        });
    }

    /** The SDK does not close a group passed via eventLoopGroup(), so we close them once the clients are closed. */
    public synchronized void shutdown() {
        groups.values().forEach(group -> group.eventLoopGroup().shutdownGracefully());
        groups.clear();
    }
}
