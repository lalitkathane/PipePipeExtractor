package org.schabi.newpipe.extractor.services.youtube;

import org.schabi.newpipe.extractor.exceptions.ParsingException;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Decoder for YouTube signature and throttling parameters.
 * Uses the local JavaScript/WebView decoder only.
 */
public final class YoutubeApiDecoder {
    @Nonnull
    private static final Map<String, String> DECODE_CACHE = new HashMap<>();

    @Nullable
    private static volatile YoutubeJavaScriptDecoder localDecoder;

    private YoutubeApiDecoder() {
    }

    @Nonnull
    static String decodeSignature(@Nonnull final String playerId,
                                  @Nonnull final String signature)
            throws IOException, org.schabi.newpipe.extractor.exceptions.AntiBotException,
            ParsingException {
        return decode(playerId, "sig", signature);
    }

    @Nonnull
    static String decodeThrottlingParameter(@Nonnull final String playerId,
                                            @Nonnull final String nParameter)
            throws IOException, org.schabi.newpipe.extractor.exceptions.AntiBotException,
            ParsingException {
        return decode(playerId, "n", nParameter);
    }

    @Nonnull
    private static String decode(@Nonnull final String playerId,
                                 @Nonnull final String paramType,
                                 @Nonnull final String value)
            throws IOException, org.schabi.newpipe.extractor.exceptions.AntiBotException,
            ParsingException {
        final String cacheKey = playerId + ":" + paramType + ":" + value;
        final String cachedResult = DECODE_CACHE.get(cacheKey);
        if (cachedResult != null) {
            return cachedResult;
        }

        final YoutubeJavaScriptDecoder decoder = localDecoder;
        if (decoder != null) {
            try {
                final BatchDecodeResult result = decoder.decodeBatch(playerId,
                        "sig".equals(paramType) ? Collections.singletonList(value) : null,
                        "n".equals(paramType) ? Collections.singletonList(value) : null);
                final String decodedValue = "sig".equals(paramType)
                        ? result.getSignatures().get(value)
                        : result.getNParameters().get(value);
                if (decodedValue == null || decodedValue.isEmpty()) {
                    throw new ParsingException("Local decoder returned empty value for: " + value);
                }
                DECODE_CACHE.put(cacheKey, decodedValue);
                return decodedValue;
            } catch (final Exception localFailure) {
                disableLocalDecoder(decoder);
            }
        }

        throw new ParsingException("No local decoder available for player: " + playerId);
    }

    static void clearCache() {
        DECODE_CACHE.clear();
    }

    private static void disableLocalDecoder(@Nonnull final YoutubeJavaScriptDecoder decoder) {
        if (localDecoder == decoder) {
            localDecoder = null;
            clearCache();
        }
    }

    public static void setLocalDecoder(@Nullable final YoutubeJavaScriptDecoder decoder) {
        localDecoder = decoder;
        clearCache();
    }

    @Nullable
    static YoutubeJavaScriptDecoder getLocalDecoder() {
        return localDecoder;
    }

    static int getCacheSize() {
        return DECODE_CACHE.size();
    }

    @Nonnull
    static BatchDecodeResult decodeBatch(@Nonnull final String playerId,
                                         @Nullable final List<String> signatureParams,
                                         @Nullable final List<String> nParams)
            throws IOException, org.schabi.newpipe.extractor.exceptions.AntiBotException,
            ParsingException {
        final YoutubeJavaScriptDecoder decoder = localDecoder;
        if (decoder != null) {
            try {
                return decoder.decodeBatch(playerId, signatureParams, nParams);
            } catch (final Exception localFailure) {
                disableLocalDecoder(decoder);
            }
        }

        final Map<String, String> sigResults = new HashMap<>();
        final Map<String, String> nResults = new HashMap<>();

        if (signatureParams != null) {
            for (final String sig : signatureParams) {
                final String cached = DECODE_CACHE.get(playerId + ":sig:" + sig);
                if (cached != null) sigResults.put(sig, cached);
            }
        }
        if (nParams != null) {
            for (final String n : nParams) {
                final String cached = DECODE_CACHE.get(playerId + ":n:" + n);
                if (cached != null) nResults.put(n, cached);
            }
        }
        return new BatchDecodeResult(sigResults, nResults);
    }

    public static class BatchDecodeResult {
        private final Map<String, String> signatures;
        private final Map<String, String> nParameters;

        public BatchDecodeResult(@Nonnull final Map<String, String> signatures,
                                 @Nonnull final Map<String, String> nParameters) {
            this.signatures = signatures;
            this.nParameters = nParameters;
        }

        @Nonnull
        public Map<String, String> getSignatures() {
            return signatures;
        }

        @Nonnull
        public Map<String, String> getNParameters() {
            return nParameters;
        }
    }
}