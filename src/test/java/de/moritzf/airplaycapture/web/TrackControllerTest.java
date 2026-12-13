package de.moritzf.airplaycapture.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import de.moritzf.airplaycapture.AppDirs;
import de.moritzf.airplaycapture.Settings;
import de.moritzf.airplaycapture.library.Library;
import de.moritzf.airplaycapture.library.LibraryGroups;
import de.moritzf.airplaycapture.library.LibraryTrack;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TrackControllerTest {

    private static final String URL = "/api/tracks/test/file/m4b";
    private MockMvc mvc;

    @BeforeEach
    void setUp(@TempDir Path folder) throws IOException {
        Library library = new Library(new AppDirs(folder), new Settings());
        Files.writeString(library.libraryDir().resolve("Book.m4b"), "0123456789");
        LibraryTrack track = new LibraryTrack();
        track.id = "test";
        track.files.put("m4b", "Book.m4b");
        library.add(track);
        mvc = MockMvcBuilders.standaloneSetup(new TrackController(library, null)).build();
    }

    @Test
    void integrationRoutesAreNotMapped() throws Exception {
        for (String route : new String[] {
            "status",
            "tracks",
            "groups",
            "log",
            "settings",
            "csrf",
        }) {
            assertEquals(
                404,
                mvc
                    .perform(get("/api/" + route))
                    .andReturn()
                    .getResponse()
                    .getStatus(),
                route
            );
        }
        assertEquals(404, mvc.perform(put("/api/settings")).andReturn().getResponse().getStatus());
        assertEquals(
            404,
            mvc.perform(delete("/api/tracks/test")).andReturn().getResponse().getStatus()
        );
        assertEquals(200, mvc.perform(get(URL)).andReturn().getResponse().getStatus());
    }

    @Test
    void zipHonorsTheDisplayedCountAndSkipsMissingOrEmptyFiles(
        @TempDir Path folder
    ) throws Exception {
        Library library = new Library(new AppDirs(folder), new Settings());
        for (String id : new String[] { "first", "second", "third" }) {
            LibraryTrack track = new LibraryTrack();
            track.id = id;
            track.title = id;
            track.album = "Book";
            track.artist = "Writer";
            track.files.put("mp3", id + ".mp3");
            library.add(track);
        }
        Path first = Files.writeString(library.libraryDir().resolve("first.mp3"), "one");
        Files.createFile(library.libraryDir().resolve("second.mp3"));
        var group = LibraryGroups.groups(library.tracks()).getFirst();
        assertEquals(3, group.bestTakes().size());
        String url = "/api/groups/" + group.key() + "/zip/mp3";
        MockMvc client = MockMvcBuilders.standaloneSetup(
            new TrackController(library, null)
        ).build();
        var partial = client.perform(get(url).param("expected", "1")).andReturn().getResponse();
        assertEquals(200, partial.getStatus());
        try (
            var zip = new ZipInputStream(new ByteArrayInputStream(partial.getContentAsByteArray()))
        ) {
            assertEquals("first.mp3", zip.getNextEntry().getName());
            assertNull(zip.getNextEntry());
        }
        Files.delete(first);
        assertEquals(
            409,
            client.perform(get(url).param("expected", "1")).andReturn().getResponse().getStatus()
        );
        assertEquals(404, client.perform(get(url)).andReturn().getResponse().getStatus());
    }

    @Test
    void supportsSuffixAndOpenEndedRanges() throws Exception {
        for (String header : new String[] { "bytes=-3", "bytes=7-" }) {
            var response = mvc.perform(get(URL).header("Range", header)).andReturn().getResponse();
            assertEquals(206, response.getStatus());
            assertEquals("bytes 7-9/10", response.getHeader("Content-Range"));
            assertEquals("789", response.getContentAsString());
        }
    }

    @Test
    void rejectsAnUnsatisfiableRange() throws Exception {
        var response = mvc.perform(get(URL).header("Range", "bytes=10-")).andReturn().getResponse();
        assertEquals(416, response.getStatus());
        assertEquals("bytes */10", response.getHeader("Content-Range"));
    }

    @Test
    void headAndDownloadKeepMediaHeaders() throws Exception {
        var response = mvc.perform(head(URL)).andReturn().getResponse();
        assertEquals("10", response.getHeader("Content-Length"));
        assertEquals("bytes", response.getHeader("Accept-Ranges"));
        response = mvc.perform(get(URL).param("download", "")).andReturn().getResponse();
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment;"));
        assertTrue(response.getHeader("Content-Disposition").contains("Book.m4b"));
    }
}
