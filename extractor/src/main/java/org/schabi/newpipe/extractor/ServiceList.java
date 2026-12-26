package org.schabi.newpipe.extractor;

import org.schabi.newpipe.extractor.services.bilibili.BilibiliService;
import org.schabi.newpipe.extractor.services.youtube.YoutubeService;
import org.schabi.newpipe.extractor.services.niconico.NiconicoService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

@SuppressWarnings({"ConstantName", "InnerAssignment"})
public final class ServiceList {
    private ServiceList() {
    }

    public static final YoutubeService YouTube = new YoutubeService(0);
    public static final BilibiliService BiliBili = new BilibiliService(5);
    public static final NiconicoService NicoNico = new NiconicoService(6);

    private static final List<StreamingService> BUILT_IN =
            Collections.unmodifiableList(Arrays.asList(YouTube, BiliBili, NicoNico));

    // Only YouTube visible in the app UI.
    private static final List<StreamingService> VISIBLE =
            Collections.unmodifiableList(Collections.singletonList(YouTube));

    public static final int FIRST_DYNAMIC_PLUGIN_ID = 1000;

    private static final Object LOCK = new Object();
    private static volatile List<StreamingService> services = VISIBLE;

    public static List<StreamingService> all() {
        return services;
    }

    public static List<StreamingService> builtIn() {
        return VISIBLE;
    }

    public static void register(@Nonnull final StreamingService service) {
        synchronized (LOCK) {
            for (final StreamingService s : services) {
                if (s.getServiceId() == service.getServiceId()) {
                    throw new IllegalArgumentException(
                            "Service id already registered: " + service.getServiceId());
                }
                if (s.getServiceInfo().getName().equals(service.getServiceInfo().getName())) {
                    throw new IllegalArgumentException(
                            "Service name already registered: "
                                    + service.getServiceInfo().getName());
                }
            }
            final List<StreamingService> copy = new ArrayList<>(services);
            copy.add(service);
            services = Collections.unmodifiableList(copy);
        }
    }

    public static void unregister(final int serviceId) {
        synchronized (LOCK) {
            final List<StreamingService> copy = new ArrayList<>(services);
            copy.removeIf(s -> s.getServiceId() == serviceId && !VISIBLE.contains(s));
            services = Collections.unmodifiableList(copy);
        }
    }

    @Nullable
    public static StreamingService getById(final int serviceId) {
        for (final StreamingService s : services) {
            if (s.getServiceId() == serviceId) {
                return s;
            }
        }
        return null;
    }
}