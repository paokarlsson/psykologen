package se.olaslab.psykologen.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import se.olaslab.psykologen.platform.json.JsonParseException;
import se.olaslab.psykologen.platform.json.codec.JsonCodec;
import se.olaslab.psykologen.platform.json.codec.JsonCodecs;
import se.olaslab.psykologen.platform.json.codec.JsonMappingException;

public class FileSessionArtifactStore implements SessionArtifactStore {

    private final Path profilePath;
    private final Path planPath;
    private final Path threadsPath;
    private final Path historyPath;

    private static final JsonCodec<List<HistoryEntry>> HISTORY = JsonCodecs.list(HistoryEntry.CODEC);

    private final Object historyLock = new Object();

    public FileSessionArtifactStore(Path baseDir) {
        this.profilePath = baseDir.resolve("profile.md");
        this.planPath = baseDir.resolve("plan.md");
        this.threadsPath = baseDir.resolve("threads.md");
        this.historyPath = baseDir.resolve("history.json");
        try {
            Files.createDirectories(baseDir);
        } catch (IOException e) {
            throw new UncheckedIOException("Kunde inte skapa lagringskatalogen " + baseDir, e);
        }
    }

    @Override
    public Optional<String> readProfile() {
        return read(profilePath);
    }

    @Override
    public void writeProfile(String content) {
        write(profilePath, content);
    }

    @Override
    public Optional<String> readPlan() {
        return read(planPath);
    }

    @Override
    public void writePlan(String content) {
        write(planPath, content);
    }

    @Override
    public Optional<String> readOpenThreads() {
        return read(threadsPath);
    }

    @Override
    public void writeOpenThreads(String content) {
        write(threadsPath, content);
    }

    @Override
    public void appendHistory(HistoryEntry entry) {
        synchronized (historyLock) {
            List<HistoryEntry> entries = new ArrayList<>(readHistoryUnlocked());
            entries.add(entry);
            try {
                Files.writeString(historyPath, HISTORY.write(entries));
            } catch (IOException | JsonMappingException e) {
                // Historikloggning får aldrig krascha samtalet
            }
        }
    }

    @Override
    public List<HistoryEntry> readHistory() {
        synchronized (historyLock) {
            return readHistoryUnlocked().stream()
                    .sorted(Comparator.comparingLong(HistoryEntry::timestamp).reversed())
                    .toList();
        }
    }

    private List<HistoryEntry> readHistoryUnlocked() {
        try {
            if (Files.exists(historyPath)) {
                return HISTORY.read(Files.readString(historyPath));
            }
        } catch (IOException | JsonParseException | JsonMappingException e) {
            // Korrupt fil: kör vidare med tom historik
        }
        return List.of();
    }

    @Override
    public void clear() {
        deleteIfExists(profilePath);
        deleteIfExists(planPath);
        deleteIfExists(threadsPath);
        deleteIfExists(historyPath);
    }

    private Optional<String> read(Path path) {
        try {
            if (Files.exists(path)) {
                return Optional.of(Files.readString(path));
            }
        } catch (IOException e) {
            // Ignorera läsfel
        }
        return Optional.empty();
    }

    /**
     * Skriver via en temporärfil och byter in den.
     *
     * <p>Profilen skrivs numera på en egen tråd samtidigt som huvudtråden bygger kontexten och
     * kan läsa samma fil. En rå {@code writeString} nollställer filen först, så en läsare kunde
     * få en halvskriven profil. Namnbytet är odelbart: läsaren ser antingen den gamla eller den
     * nya filen, aldrig något däremellan.
     */
    private void write(Path path, String content) {
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.writeString(temp, content);
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            deleteIfExists(temp);
            throw new UncheckedIOException(e);
        }
    }

    private void deleteIfExists(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            // Ignorera städfel
        }
    }
}
