package dev.uns.updater;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;

/** Waits for the game to exit before replacing the loaded UNS JAR. */
public final class UpdateInstaller {
    private static final Pattern UNS_JAR_NAME=Pattern.compile(
        "^uns(?:-\\d+\\.\\d+\\.\\d+(?:[-+][0-9A-Za-z.-]+)?)?\\.jar$",Pattern.CASE_INSENSITIVE);

    private UpdateInstaller() {}

    public static void main(String[] args) {
        if(args.length!=4 && args.length!=5) {
            System.err.println("Expected process ID, old mod JAR path, staged update path, and new mod JAR path.");
            return;
        }
        try {
            long processId=Long.parseLong(args[0]);
            Path target=Path.of(args[1]);
            Path staged=Path.of(args[2]);
            Path destination=Path.of(args[3]);
            waitForGame(processId);
            if(args.length==5) {
                java.util.Properties plan=new java.util.Properties();
                try(var input=Files.newInputStream(Path.of(args[4]))) {plan.load(input);}
                Path parent=target.toAbsolutePath().normalize().getParent();
                target=Path.of(plan.getProperty("target")).toAbsolutePath().normalize();
                staged=Path.of(plan.getProperty("staged")).toAbsolutePath().normalize();
                destination=Path.of(plan.getProperty("destination")).toAbsolutePath().normalize();
                if(!parent.equals(target.getParent()) || !parent.equals(staged.getParent())
                        || !parent.equals(destination.getParent())) throw new IOException("Update paths changed directories.");
            }
            replaceJar(target,staged,destination);
        } catch(InterruptedException ex) {
            Thread.currentThread().interrupt();
            System.err.println("Updater was interrupted before replacing the mod JAR.");
        } catch(IOException | IllegalArgumentException ex) {
            System.err.println("Could not install the staged UNS update: "+ex.getMessage());
            ex.printStackTrace(System.err);
        }
    }

    private static void waitForGame(long processId) throws InterruptedException,IOException {
        long deadline=System.currentTimeMillis()+60L*60L*1000L;
        while(isAlive(processId) && System.currentTimeMillis()<deadline) Thread.sleep(1000);
        if(isAlive(processId)) throw new IOException("Minecraft did not exit within one hour.");
    }

    private static boolean isAlive(long processId) {
        return ProcessHandle.of(processId).map(ProcessHandle::isAlive).orElse(false);
    }

    private static void replaceJar(Path target,Path staged,Path destination) throws IOException,InterruptedException {
        target=target.toAbsolutePath().normalize();
        staged=staged.toAbsolutePath().normalize();
        destination=destination.toAbsolutePath().normalize();
        if(!Files.isRegularFile(staged))
            throw new IOException("The staged update is missing.");
        if(Files.exists(target) && !Files.isRegularFile(target))
            throw new IOException("The UNS install target is not a regular file.");
        if(Files.exists(destination) && !Files.isRegularFile(destination))
            throw new IOException("The new UNS JAR path is not a regular file.");

        if(!target.equals(destination) && Files.isRegularFile(target)) {
            Path backup=target.resolveSibling(target.getFileName()+".uns-updater-backup-"+System.nanoTime());
            moveWithRetry(target,backup,false);
            try {
                moveWithRetry(staged,destination,true);
            } catch(IOException ex) {
                try {
                    Files.move(backup,target,StandardCopyOption.REPLACE_EXISTING);
                } catch(IOException restoreError) {
                    ex.addSuppressed(restoreError);
                }
                throw ex;
            }
            deleteWithRetry(backup);
        } else {
            moveWithRetry(staged,destination,true);
        }
        deleteOldUnsJars(destination.getParent(),destination);
    }

    private static void moveWithRetry(Path source,Path destination,boolean replace)
        throws IOException,InterruptedException {
        IOException lastError=null;
        for(int attempt=0;attempt<60;attempt++) {
            try {
                if(replace) Files.move(source,destination,StandardCopyOption.REPLACE_EXISTING);
                else Files.move(source,destination);
                return;
            } catch(IOException ex) {
                lastError=ex;
                Thread.sleep(1000);
            }
        }
        throw lastError==null?new IOException("Could not move "+source+" to "+destination+"."):lastError;
    }

    private static void deleteWithRetry(Path path) throws IOException,InterruptedException {
        IOException lastError=null;
        for(int attempt=0;attempt<60;attempt++) {
            try {
                Files.deleteIfExists(path);
                return;
            } catch(IOException ex) {
                lastError=ex;
                Thread.sleep(1000);
            }
        }
        throw lastError==null?new IOException("Could not delete "+path+"."):lastError;
    }

    private static void deleteOldUnsJars(Path directory,Path installedJar) throws IOException,InterruptedException {
        if(directory==null) throw new IOException("The new UNS JAR has no parent directory.");
        Path keep=installedJar.toAbsolutePath().normalize();
        try(var entries=Files.list(directory)) {
            for(Path path:entries.filter(Files::isRegularFile)
                .filter(p->UNS_JAR_NAME.matcher(p.getFileName().toString()).matches())
                .toList()) {
                if(!path.toAbsolutePath().normalize().equals(keep)) deleteWithRetry(path);
            }
        }
    }
}
