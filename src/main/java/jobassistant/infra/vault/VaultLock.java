package jobassistant.infra.vault;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import jobassistant.app.port.VaultInUseException;

/**
 * The exclusive lock on {@value #FILE} that whoever has the vault open holds (SRS-63, assumption A9).
 * The operating system gives it back when the process ends, however it ends, so the file staying
 * behind locks nobody out. It is never deleted: a process could then lock a file others no longer see.
 */
final class VaultLock implements AutoCloseable {

    static final String FILE = "vault.lock";

    private final FileChannel channel;

    private VaultLock(FileChannel channel) {
        this.channel = channel;
    }

    /** @throws VaultInUseException if it is taken, in this process or another */
    static VaultLock take(Path folder) {
        FileChannel channel;
        try {
            channel = FileChannel.open(folder.resolve(FILE), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new VaultException("The vault could not be locked for use", e);
        }
        VaultLock lock = new VaultLock(channel);
        try {
            if (channel.tryLock() == null) {
                throw new VaultInUseException();
            }
            return lock;
        } catch (OverlappingFileLockException e) {
            lock.close();
            throw new VaultInUseException();
        } catch (IOException e) {
            lock.close();
            throw new VaultException("The vault could not be locked for use", e);
        } catch (VaultInUseException e) {
            lock.close();
            throw e;
        }
    }

    @Override
    public void close() {
        try {
            channel.close();
        } catch (IOException e) {
            throw new VaultException("The lock on the vault could not be given back", e);
        }
    }
}
