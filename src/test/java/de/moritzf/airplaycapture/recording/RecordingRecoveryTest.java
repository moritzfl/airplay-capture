package de.moritzf.airplaycapture.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.moritzf.airplaycapture.AppDirs;
import de.moritzf.airplaycapture.Settings;
import de.moritzf.airplaycapture.UiState;
import de.moritzf.airplaycapture.library.Library;
import de.moritzf.airplaycapture.media.AlacConfig;
import de.moritzf.airplaycapture.media.CafWriter;
import de.moritzf.airplaycapture.media.Transcoder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RecordingRecoveryTest {

    @ParameterizedTest
    @ValueSource(strings = { "missing", "empty", "never started" })
    void missingRawChapterStopsAutomaticAssemblyBeforeCleanup(
        String failure,
        @TempDir Path data
    ) throws Exception {
        AppDirs dirs = new AppDirs(data);
        dirs.createDirectories();
        Settings settings = new Settings();
        settings.metadataEnrichmentEnabled = false;
        settings.audiobookAutoAssemble = true;
        settings.audiobookKeepChapters = false;
        settings.audiobookLookupEnabled = false;
        settings.audiobookLookupMusicBrainz = false;
        settings.audiobookCatalogChapters = false;
        settings.minTrackSeconds = 0;
        settings.formats.clear();
        Library library = new Library(dirs, settings);
        var recorder = new RecordingManager(
            dirs,
            library,
            new Transcoder(settings),
            new UiState(),
            settings
        );
        var config = new AlacConfig(352, 0, 16, 40, 10, 14, 2, 255, 0, 0, 44100);
        byte[] frame = CafWriter.silentFrame(config);
        try {
            recorder.onStreamConfigured(config);
            for (int i = 1; i <= 2; i++) {
                if (i == 2 && failure.equals("never started")) {
                    Files.move(dirs.tmpDir(), data.resolve("offline"));
                }
                recorder.onMetadata(
                    new TrackMetadata("Part " + i, "Author", "Book", "Audiobook", i, null, 8)
                );
                recorder.onAudio(0, frame, 0, frame.length, 352);
                recorder.onFlush();
            }
            var missing = library
                .tracks()
                .stream()
                .filter(t -> t.trackNumber == 2)
                .findFirst()
                .orElseThrow();
            Path file = dirs.tmpDir().resolve(missing.id + ".caf");
            switch (failure) {
                case "missing" -> Files.delete(file);
                case "empty" -> Files.write(file, new byte[0]);
                case "never started" -> Files.move(data.resolve("offline"), dirs.tmpDir());
            }
        } finally {
            recorder.shutdown();
        }
        var saved = new Library(dirs, settings).tracks();
        assertEquals(2, saved.size());
        var first = saved
            .stream()
            .filter(t -> t.trackNumber == 1)
            .findFirst()
            .orElseThrow();
        assertTrue(first.error.contains("Part 2"), first.error);
        assertTrue(Files.isRegularFile(dirs.tmpDir().resolve(first.id + ".caf")));
    }

    @Test
    void retainsAudioAfterATemporaryOpenFailure(@TempDir Path data) throws Exception {
        AppDirs dirs = new AppDirs(data);
        dirs.createDirectories();
        Settings settings = new Settings();
        settings.metadataEnrichmentEnabled = false;
        settings.audiobookEnabled = false;
        settings.ffmpegPath = data.resolve("missing-ffmpeg").toString();
        Library library = new Library(dirs, settings);
        RecordingManager recorder = new RecordingManager(
            dirs,
            library,
            new Transcoder(settings),
            new UiState(),
            settings
        );
        var config = new AlacConfig(352, 0, 16, 40, 10, 14, 2, 255, 0, 0, 44100);
        byte[] frame = CafWriter.silentFrame(config);
        try {
            recorder.onStreamConfigured(config);
            Files.delete(dirs.tmpDir());
            recorder.onAudio(0, frame, 0, frame.length, 352);
            Files.createDirectories(dirs.tmpDir());
            for (int i = 1; i <= 750; i++) recorder.onAudio(i * 352, frame, 0, frame.length, 352);
            recorder.onFlush();
        } finally {
            recorder.shutdown();
        }
        var saved = new Library(dirs, settings).tracks().getFirst();
        assertTrue(saved.incomplete);
        assertEquals(5986, saved.durationMs);
        assertTrue(saved.error.contains("started late"));
        assertTrue(saved.error.contains("ffmpeg"));
        assertTrue(Files.size(library.file(saved, "caf")) >= 750L * frame.length);
    }
}
