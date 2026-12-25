package org.schabi.newpipe.extractor.services.youtube;

import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.exceptions.AntiBotException;
import org.schabi.newpipe.extractor.utils.Parser;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Manage the extraction and the usage of YouTube's player JavaScript needed data in the YouTube
 * service.
 *
 * <p>
 * YouTube restrict streaming their media in multiple ways by requiring their HTML5 clients to use
 * a signature timestamp, and on streaming URLs a signature deobfuscation function for some
 * contents and a throttling parameter deobfuscation one for all contents.
 * </p>
 *
 * <p>
 * This class provides access to methods which allows to get base JavaScript player's signature
 * timestamp and to deobfuscate streaming URLs' signature and/or throttling parameter of HTML5
 * clients using the local decoder.
 * </p>
 */
public final class YoutubeJavaScriptPlayerManager {

    private static final Pattern THROTTLING_PARAM_PATTERN = Pattern.compile("[&?]n=([^&]+)");

    private static final long PLAYER_METADATA_TTL_MILLIS = 24L * 60L * 60L * 1000L;

    @Nullable
    private static PlayerMetadata playerMetadata;

    private YoutubeJavaScriptPlayerManager() {
    }

    @Nonnull
    public static Integer getSignatureTimestamp(@Nonnull final String videoId)
            throws IOException, AntiBotException, ParsingException {
        final long startedAtNanos = System.nanoTime();
        final int signatureTimestamp = getPlayerMetadata(videoId).signatureTimestamp;
        logPerformance(videoId, "ejs.signatureTimestamp", startedAtNanos);
        return signatureTimestamp;
    }

    @Nonnull
    public static String deobfuscateSignature(@Nonnull final String videoId,
                                              @Nonnull final String obfuscatedSignature)
            throws IOException, AntiBotException, ParsingException {
        return YoutubeApiDecoder.decodeSignature(
                getPlayerMetadata(videoId).playerId, obfuscatedSignature);
    }

    @Nonnull
    public static String getUrlWithThrottlingParameterDeobfuscated(
            @Nonnull final String videoId,
            @Nonnull final String streamingUrl)
            throws IOException, AntiBotException, ParsingException {
        final String obfuscatedThrottlingParameter =
                getThrottlingParameterFromStreamingUrl(streamingUrl);
        if (obfuscatedThrottlingParameter == null) {
            return streamingUrl;
        }

        final PlayerMetadata metadata = getPlayerMetadata(videoId);

        final String deobfuscatedThrottlingParameter =
                YoutubeApiDecoder.decodeThrottlingParameter(
                        metadata.playerId, obfuscatedThrottlingParameter);

        return streamingUrl.replace(
                obfuscatedThrottlingParameter, deobfuscatedThrottlingParameter);
    }

    public static void clearAllCaches() {
        playerMetadata = null;
        YoutubeApiDecoder.clearCache();
    }

    public static void clearThrottlingParametersCache() {
        YoutubeApiDecoder.clearCache();
    }

    public static int getThrottlingParametersCacheSize() {
        return YoutubeApiDecoder.getCacheSize();
    }

    @Nullable
    public static String getThrottlingParameterFromStreamingUrl(
            @Nonnull final String streamingUrl) {
        try {
            return Parser.matchGroup1(THROTTLING_PARAM_PATTERN, streamingUrl);
        } catch (final Parser.RegexException e) {
            return null;
        }
    }

    @Nonnull
    public static YoutubeApiDecoder.BatchDecodeResult deobfuscateBatch(
            @Nonnull final String videoId,
            @Nullable final List<String> signatures,
            @Nullable final List<String> throttlingParams)
            throws IOException, AntiBotException, ParsingException {
        final String playerId = getPlayerMetadata(videoId).playerId;
        final long startedAtNanos = System.nanoTime();
        final YoutubeApiDecoder.BatchDecodeResult result =
                YoutubeApiDecoder.decodeBatch(playerId, signatures, throttlingParams);
        logPerformanceIfSlow(videoId, "ejs.batch.decode", startedAtNanos);
        return result;
    }

    @Nonnull
    private static PlayerMetadata getPlayerMetadata(@Nonnull final String videoId)
            throws IOException, AntiBotException, ParsingException {
        final PlayerMetadata currentMetadata = playerMetadata;
        if (currentMetadata != null && !currentMetadata.isExpired()) {
            return currentMetadata;
        }

        final long startedAtNanos = System.nanoTime();
        final YoutubeJavaScriptDecoder decoder = YoutubeApiDecoder.getLocalDecoder();
        if (decoder != null) {
            try {
                final YoutubeJavaScriptDecoder.PlayerData data = decoder.getPlayerData(videoId);
                playerMetadata = new PlayerMetadata(data.getPlayerId(),
                        data.getSignatureTimestamp(),
                        System.currentTimeMillis() + PLAYER_METADATA_TTL_MILLIS);
                logPerformance(videoId, "ejs.playerMetadata.local", startedAtNanos);
                return playerMetadata;
            } catch (final IOException | AntiBotException | ParsingException | RuntimeException e) {
                logPerformance(videoId, "ejs.playerMetadata.localFailed", startedAtNanos);
            }
        }

        throw new ParsingException("No local decoder available to resolve player metadata");
    }

    private static void logPerformance(@Nonnull final String videoId,
                                       @Nonnull final String stage,
                                       final long startedAtNanos) {
        System.out.println("YT_PERF videoId=" + videoId + " stage=" + stage
                + " durationMs="
                + java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(
                        System.nanoTime() - startedAtNanos));
    }

    private static void logPerformanceIfSlow(@Nonnull final String videoId,
                                             @Nonnull final String stage,
                                             final long startedAtNanos) {
        final long durationMs = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startedAtNanos);
        if (durationMs >= 5) {
            System.out.println("YT_PERF videoId=" + videoId + " stage=" + stage
                    + " durationMs=" + durationMs);
        }
    }

    private static final class PlayerMetadata {
        @Nonnull
        private final String playerId;
        private final int signatureTimestamp;
        private final long expiresAt;

        private PlayerMetadata(@Nonnull final String playerId,
                               final int signatureTimestamp,
                               final long expiresAt) {
            this.playerId = playerId;
            this.signatureTimestamp = signatureTimestamp;
            this.expiresAt = expiresAt;
        }

        private boolean isExpired() {
            return System.currentTimeMillis() >= expiresAt;
        }
    }
}