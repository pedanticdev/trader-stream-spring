package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Metaspace pressure - dynamic class loading to stress class unloading paths.
 *
 * <p>Creates classes dynamically to pressure metaspace. Different collectors
 * handle class unloading differently:</p>
 * <ul>
 *   <li>G1: Class unloading at safepoint (can cause pauses)</li>
 *   <li>ZGC/Shenandoah: Concurrent class unloading</li>
 *   <li>C4: Concurrent class unloading</li>
 * </ul>
 *
 * <p>Uses Proxy generation as a lightweight way to create class metadata.</p>
 */
@Component
public class MetaspacePressureStrategy implements AllocationStrategy {

    private static final Logger log = LoggerFactory.getLogger(MetaspacePressureStrategy.class);
    private static final int MAX_CLASSES = 10000;
    private static final int INTERFACE_COUNT = 10;

    private final AllocationMode mode = new AllocationMode.MetaspacePressure();
    private final Map<String, Class<?>> generatedClasses = new ConcurrentHashMap<>();
    private final List<Object> proxyInstances = new ArrayList<>();
    private final AtomicLong classCounter = new AtomicLong(0);

    // Define interfaces for proxy generation
    private interface StressInterface0 { void method(); }
    private interface StressInterface1 { void method(); }
    private interface StressInterface2 { void method(); }
    private interface StressInterface3 { void method(); }
    private interface StressInterface4 { void method(); }
    private interface StressInterface5 { void method(); }
    private interface StressInterface6 { void method(); }
    private interface StressInterface7 { void method(); }
    private interface StressInterface8 { void method(); }
    private interface StressInterface9 { void method(); }

    private final Class<?>[] interfaces = {
        StressInterface0.class, StressInterface1.class, StressInterface2.class,
        StressInterface3.class, StressInterface4.class, StressInterface5.class,
        StressInterface6.class, StressInterface7.class, StressInterface8.class,
        StressInterface9.class
    };

    private final InvocationHandler handler = (proxy, method, args) -> null;

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        generatedClasses.clear();
        proxyInstances.clear();
        classCounter.set(0);

        // Pre-generate some classes
        int initialCount = liveSetSizeMB * 10;
        for (int i = 0; i < initialCount && i < MAX_CLASSES / 2; i++) {
            generateProxy();
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        // For metaspace pressure, we interpret bytesToAllocate as number of classes to generate
        int classesToGenerate = (int) Math.min(bytesToAllocate / 1000, 100);
        int generated = 0;
        long bytesEstimate = 0;

        for (int i = 0; i < classesToGenerate; i++) {
            Object proxy = generateProxy();
            if (proxy != null) {
                generated++;
                // Estimate ~8KB per proxy class in metaspace
                bytesEstimate += 8192;

                // Occasionally clear old proxies to trigger class unloading
                if (ThreadLocalRandom.current().nextDouble() < 0.05 && proxyInstances.size() > MAX_CLASSES / 2) {
                    int toRemove = proxyInstances.size() / 4;
                    for (int j = 0; j < toRemove; j++) {
                        if (!proxyInstances.isEmpty()) {
                            proxyInstances.remove(ThreadLocalRandom.current().nextInt(proxyInstances.size()));
                        }
                    }
                }
            }
        }

        return new AllocationResult(generated, bytesEstimate, proxyInstances.size());
    }

    private Object generateProxy() {
        try {
            // Select a random interface to vary the proxy types
            int idx = ThreadLocalRandom.current().nextInt(INTERFACE_COUNT);
            Class<?> interfaceClass = interfaces[idx];

            Object proxy = Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{interfaceClass},
                handler
            );

            proxyInstances.add(proxy);
            String key = "proxy-" + classCounter.incrementAndGet();
            generatedClasses.put(key, proxy.getClass());

            return proxy;
        } catch (Exception e) {
            log.trace("Failed to generate proxy: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public void cleanup() {
        proxyInstances.clear();
        generatedClasses.clear();
    }

    @Override
    public String targetCollectorPattern() {
        return "Metaspace|Class Unloading";
    }

    @Override
    public int getRetainedCount() {
        return proxyInstances.size();
    }

    @Override
    public long getRetainedSize() {
        // Estimate metaspace usage
        return (long) proxyInstances.size() * 8192;
    }
}
