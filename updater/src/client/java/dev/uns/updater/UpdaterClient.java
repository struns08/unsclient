package dev.uns.updater;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Updates the UNS JAR loaded by the current Fabric instance. */
public final class UpdaterClient implements ClientModInitializer {
    private static final URI RELEASE_URI=URI.create("https://api.github.com/repos/struns08/unsclient/releases?per_page=100&page=");
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final long CHECK_INTERVAL_MILLIS=5*60*1000L;
    private static final long REMINDER_INTERVAL_MILLIS=60*1000L;
    private static final AtomicBoolean CHECK_RUNNING=new AtomicBoolean();
    private static final AtomicBoolean DOWNLOAD_RUNNING=new AtomicBoolean();
    private static final AtomicBoolean UPDATE_REQUESTED=new AtomicBoolean();
    private static final Logger LOGGER=LoggerFactory.getLogger("UNS Updater");
    private static final Pattern VERSION=Pattern.compile("^v?(\\d+)\\.(\\d+)\\.(\\d+)(?:[-+][0-9A-Za-z.-]+)?$");
    private static final Pattern UNS_JAR_NAME=Pattern.compile("^uns(?:-\\d+\\.\\d+\\.\\d+(?:[-+][0-9A-Za-z.-]+)?)?\\.jar$",
        Pattern.CASE_INSENSITIVE);
    private static final long MAX_JAR_SIZE=100L*1024L*1024L;
    private static volatile long nextCheckAt=Long.MAX_VALUE;
    private static volatile long nextReminderAt;
    private static volatile boolean hasConnectedToHypixel;
    private static volatile boolean latestStatusPending;
    private static volatile boolean latestStatusSent;
    private static volatile Version latestStatusVersion;
    private static volatile Release availableRelease;
    private static volatile Version pendingInstallVersion;
    private static volatile Path pendingStage;
    private static volatile boolean autoDownload;
    private static Process installerProcess;
    private static volatile String notifiedVersion="";
    private static volatile String lastCheckError="";

    private record ReleaseInfo(Version version,JsonArray assets) {}
    private record Release(Version version,URI downloadUrl,String sha256,long size) {}
    private record Version(int major,int minor,int patch) implements Comparable<Version> {
        static Version parse(String value) {
            Matcher matcher=VERSION.matcher(value.strip());
            if(!matcher.matches()) throw new IllegalStateException("Unsupported release version: "+value);
            try {
                return new Version(Integer.parseInt(matcher.group(1)),Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(3)));
            } catch(NumberFormatException ex) {
                throw new IllegalStateException("Release version is out of range.",ex);
            }
        }

        @Override public int compareTo(Version other) {
            int majorOrder=Integer.compare(major,other.major);
            if(majorOrder!=0) return majorOrder;
            int minorOrder=Integer.compare(minor,other.minor);
            return minorOrder!=0?minorOrder:Integer.compare(patch,other.patch);
        }

        String text() { return major+"."+minor+"."+patch; }
    }

    @Override public void onInitializeClient() {
        loadSettings();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,registryAccess)->{
            dispatcher.register(ClientCommands.literal("unsupdate").executes(context->requestUpdate(Minecraft.getInstance())));
            dispatcher.register(ClientCommands.literal("unsupdater")
                .executes(context->requestUpdate(Minecraft.getInstance()))
                .then(ClientCommands.literal("auto").executes(context->toggleAuto(Minecraft.getInstance()))));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            long now=System.currentTimeMillis();
            if(isOnHypixel(client)) {
                if(!hasConnectedToHypixel) {
                    hasConnectedToHypixel=true;
                    nextCheckAt=now;
                }
                startCheck(client,false);
                notifyLatestStatusIfNeeded(client);
                notifyAvailableIfNeeded(client);
            }
            if(UPDATE_REQUESTED.get() && !DOWNLOAD_RUNNING.get()) startCheck(client,true);
            remindIfNeeded(client,now);
        });
    }

    private static Path settingsFile() {return FabricLoader.getInstance().getConfigDir().resolve("uns-updater/settings.properties");}
    private static void loadSettings() {
        Path path=settingsFile();
        if(!Files.isRegularFile(path)) return;
        try(var input=Files.newInputStream(path)) {
            java.util.Properties settings=new java.util.Properties();settings.load(input);
            autoDownload=Boolean.parseBoolean(settings.getProperty("autoDownload","false"));
        } catch(IOException ex) {LOGGER.warn("Could not read updater settings",ex);}
    }
    private static int toggleAuto(Minecraft client) {
        boolean enabled=!autoDownload;
        Path path=settingsFile();
        try {
            Files.createDirectories(path.getParent());
            java.util.Properties settings=new java.util.Properties();
            settings.setProperty("autoDownload",Boolean.toString(enabled));
            try(var output=Files.newOutputStream(path)) {settings.store(output,"UNS Updater settings");}
            autoDownload=enabled;
        } catch(IOException ex) {
            sendChat(client,message(ChatFormatting.RED,"Could not save auto-download setting: "+ex.getMessage()));return 0;
        }
        sendChat(client,message(ChatFormatting.WHITE,"Automatic downloads "+(enabled?"enabled.":"disabled.")));
        if(enabled) requestUpdate(client);
        return 1;
    }

    private static void startCheck(Minecraft client,boolean force) {
        long now=System.currentTimeMillis();
        if(!force && (!hasConnectedToHypixel || now<nextCheckAt)) return;
        if(!CHECK_RUNNING.compareAndSet(false,true)) return;
        if(hasConnectedToHypixel && nextCheckAt<=now) {
            do { nextCheckAt+=CHECK_INTERVAL_MILLIS; } while(nextCheckAt<=now);
        }
        CompletableFuture.runAsync(()->{
            try {
                checkForUpdate(client);
            } finally {
                CHECK_RUNNING.set(false);
            }
        });
    }

    private static boolean isOnHypixel(Minecraft client) {
        if(client.player==null) return false;
        var server=client.getCurrentServer();
        if(server==null || server.ip==null) return false;
        String host=server.ip.toLowerCase(Locale.ROOT).split(":")[0];
        return host.equals("hypixel.net") || host.endsWith(".hypixel.net");
    }

    private static int requestUpdate(Minecraft client) {
        if(DOWNLOAD_RUNNING.get()) {
            UPDATE_REQUESTED.set(true);
            sendChat(client,message(ChatFormatting.YELLOW,"Checking again for the newest version after this download."));
            return 1;
        }
        UPDATE_REQUESTED.set(true);
        sendChat(client,message(ChatFormatting.GRAY,"Checking GitHub for an update..."));
        startCheck(client,true);
        return 1;
    }

    private static void notifyLatestStatusIfNeeded(Minecraft client) {
        if(client.player==null || !latestStatusPending || latestStatusSent) return;
        latestStatusPending=false;
        latestStatusSent=true;
        Version current=latestStatusVersion;
        client.player.sendSystemMessage(latestMessage(current));
    }

    private static void notifyAvailableIfNeeded(Minecraft client) {
        Release release=availableRelease;
        if(client.player==null || release==null || pendingInstallVersion!=null || DOWNLOAD_RUNNING.get()) return;
        String version=release.version().text();
        if(version.equals(notifiedVersion)) return;
        notifiedVersion=version;
        client.player.sendSystemMessage(updateAvailableMessage(release.version()));
    }

    private static void remindIfNeeded(Minecraft client,long now) {
        Version pending=pendingInstallVersion;
        if(client.player==null || pending==null || now<nextReminderAt) return;
        client.player.sendSystemMessage(restartPrompt(pending));
        nextReminderAt=now+REMINDER_INTERVAL_MILLIS;
    }

    private static MutableComponent prefix() {
        return Component.empty().append(Component.literal("[UNS UPDATER] ")
            .withStyle(ChatFormatting.DARK_PURPLE,ChatFormatting.BOLD));
    }

    private static MutableComponent message(ChatFormatting color,String text) {
        return prefix().append(Component.literal(text).withStyle(color));
    }

    private static MutableComponent latestMessage(Version version) {
        MutableComponent result=prefix().append(Component.literal("Running on the latest version").withStyle(ChatFormatting.GREEN));
        if(version!=null)
            result.append(Component.literal(" (v"+version.text()+")").withStyle(ChatFormatting.AQUA));
        return result.append(Component.literal(".").withStyle(ChatFormatting.GREEN));
    }

    private static MutableComponent updateAvailableMessage(Version version) {
        return prefix()
            .append(Component.literal("Update available: ").withStyle(ChatFormatting.GOLD))
            .append(Component.literal("v"+version.text()).withStyle(ChatFormatting.AQUA))
            .append(Component.literal(" | Run ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal("/unsupdate").withStyle(ChatFormatting.YELLOW))
            .append(Component.literal(" to download.").withStyle(ChatFormatting.GRAY));
    }

    private static MutableComponent restartPrompt(Version version) {
        return prefix()
            .append(Component.literal("Update v"+version.text()+" is ready. ").withStyle(ChatFormatting.GREEN))
            .append(Component.literal("Restart Minecraft to install it.").withStyle(ChatFormatting.GOLD));
    }

    private static void sendChat(Minecraft client,MutableComponent message) {
        client.execute(()->{
            if(client.player!=null) client.player.sendSystemMessage(message);
        });
    }

    private static void checkForUpdate(Minecraft client) {
        try {
            Release release=findNewestRelease();
            Version current=installedVersion();
            lastCheckError="";
            if(current!=null && release.version().compareTo(current)<=0) {
                availableRelease=null;
                notifiedVersion="";
                latestStatusPending=hasConnectedToHypixel && !latestStatusSent;
                latestStatusVersion=release.version();
                if(UPDATE_REQUESTED.getAndSet(false))
                    sendChat(client,message(ChatFormatting.GREEN,"You already have the latest UNS version."));
                return;
            }
            latestStatusPending=false;
            availableRelease=null;
            if(pendingInstallVersion!=null && release.version().compareTo(pendingInstallVersion)<=0) {
                if(UPDATE_REQUESTED.getAndSet(false)) sendChat(client,restartPrompt(pendingInstallVersion));
                return;
            }
            availableRelease=release;
            boolean requested=UPDATE_REQUESTED.getAndSet(false);
            if(requested || autoDownload || pendingInstallVersion!=null) beginDownload(client,release);
        } catch(InterruptedException ex) {
            Thread.currentThread().interrupt();
            reportCheckFailure(client,"The update check was interrupted.",ex);
        } catch(IOException ex) {
            reportCheckFailure(client,"Could not check the latest UNS release: "+ex.getMessage(),ex);
        } catch(JsonParseException | IllegalArgumentException | IllegalStateException ex) {
            reportCheckFailure(client,"Could not process the latest UNS release: "+ex.getMessage(),ex);
        }
    }

    private static void reportCheckFailure(Minecraft client,String message,Exception ex) {
        boolean requested=UPDATE_REQUESTED.getAndSet(false);
        if(requested || !message.equals(lastCheckError))
            sendChat(client,message(ChatFormatting.RED,message));
        lastCheckError=message;
        LOGGER.warn("{}",message,ex);
    }

    private static Version installedVersion() {
        var container=FabricLoader.getInstance().getModContainer("uns").orElse(null);
        return container==null?null:Version.parse(container.getMetadata().getVersion().getFriendlyString());
    }

    private static void beginDownload(Minecraft client,Release release) {
        if(pendingInstallVersion!=null && release.version().compareTo(pendingInstallVersion)<=0) {
            sendChat(client,restartPrompt(pendingInstallVersion));
            return;
        }
        if(!DOWNLOAD_RUNNING.compareAndSet(false,true)) {
            sendChat(client,message(ChatFormatting.YELLOW,"The download is already in progress."));
            return;
        }
        sendChat(client,message(ChatFormatting.YELLOW,"Downloading version "+release.version().text()+"..."));
        CompletableFuture.runAsync(()->{
            try {
                Path target=targetForUpdate(release.version());
                Version previous=pendingInstallVersion;
                Release downloaded=downloadAndStage(target,release);
                pendingInstallVersion=downloaded.version();
                nextReminderAt=System.currentTimeMillis()+REMINDER_INTERVAL_MILLIS;
                availableRelease=null;
                if(previous!=null && downloaded.version().compareTo(previous)>0)
                    sendChat(client,message(ChatFormatting.WHITE,"Replaced queued update v"+previous.text()+" with newer v"+downloaded.version().text()+"."));
                sendChat(client,restartPrompt(downloaded.version()));
            } catch(InterruptedException ex) {
                Thread.currentThread().interrupt();
                reportDownloadFailure(client,"The download was interrupted.",ex);
            } catch(IOException ex) {
                reportDownloadFailure(client,"Could not download or stage the update: "+ex.getMessage(),ex);
            } catch(JsonParseException | IllegalArgumentException | IllegalStateException ex) {
                reportDownloadFailure(client,"Could not validate the update: "+ex.getMessage(),ex);
            } finally {
                DOWNLOAD_RUNNING.set(false);
                if(UPDATE_REQUESTED.get()) startCheck(client,true);
            }
        });
    }

    private static void reportDownloadFailure(Minecraft client,String message,Exception ex) {
        sendChat(client,message(ChatFormatting.RED,message));
        LOGGER.warn("{}",message,ex);
    }

    private static Path targetForUpdate(Version version) throws IOException {
        var container=FabricLoader.getInstance().getModContainer("uns").orElse(null);
        if(container!=null) {
            Path target=container.getOrigin().getPaths().stream()
                .filter(path->Files.isRegularFile(path)
                    && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                .findFirst().orElse(null);
            if(target==null) throw new IllegalStateException("UNS is not loaded from a JAR.");
            return target;
        }
        Path modsDirectory=FabricLoader.getInstance().getGameDir().resolve("mods");
        Files.createDirectories(modsDirectory);
        Path existing=findExistingUnsJar(modsDirectory);
        if(existing!=null) return existing;
        return modsDirectory.resolve("uns-"+version.text()+".jar");
    }

    private static Path findExistingUnsJar(Path modsDirectory) throws IOException {
        try(var paths=Files.list(modsDirectory)) {
            var matches=paths.filter(Files::isRegularFile)
                .filter(path->UNS_JAR_NAME.matcher(path.getFileName().toString()).matches())
                .toList();
            if(matches.size()>1)
                LOGGER.warn("Multiple UNS JARs are present; the installer will remove old copies after updating.");
            return matches.isEmpty()?null:matches.get(0);
        }
    }

    private static Release findNewestRelease() throws IOException,InterruptedException {
        Release newest=null;
        for(int page=1;;page++) {
            HttpRequest request=HttpRequest.newBuilder(URI.create(RELEASE_URI.toString()+page))
                .timeout(Duration.ofSeconds(20)).header("Accept","application/vnd.github+json")
                .header("Cache-Control","no-cache").header("User-Agent","UNS-Minecraft-Updater").GET().build();
            HttpResponse<String> response=HTTP.send(request,HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()!=200) throw new IOException("GitHub returned HTTP "+response.statusCode()+" for releases.");
            JsonArray releases=JsonParser.parseString(response.body()).getAsJsonArray();
            for(JsonElement entry:releases) {
                JsonObject json=entry.getAsJsonObject();
                if(json.has("draft") && json.get("draft").getAsBoolean()) continue;
                Version version;
                try {version=Version.parse(json.get("tag_name").getAsString());}
                catch(RuntimeException ex) {continue;}
                if(newest!=null && version.compareTo(newest.version())<=0) continue;
                try {newest=parseReleaseAsset(new ReleaseInfo(version,json.getAsJsonArray("assets")));}
                catch(RuntimeException ex) {LOGGER.debug("Skipping release without a valid UNS asset: {}",version.text(),ex);}
            }
            if(releases.size()<100) break;
        }
        if(newest==null) throw new IOException("No published UNS release with a valid mod JAR was found.");
        return newest;
    }
    private static ReleaseInfo parseReleaseInfo(String body) {
        JsonObject release=JsonParser.parseString(body).getAsJsonObject();
        Version version=Version.parse(release.get("tag_name").getAsString());
        return new ReleaseInfo(version,release.getAsJsonArray("assets"));
    }

    private static Release parseReleaseAsset(ReleaseInfo latest) {
        JsonArray assets=latest.assets();
        if(assets==null) throw new IllegalStateException("Latest release has no assets.");
        String expectedName="uns-"+latest.version().text()+".jar";
        for(JsonElement element:assets) {
            JsonObject asset=element.getAsJsonObject();
            String name=asset.get("name").getAsString();
            if(!UNS_JAR_NAME.matcher(name).matches() || !name.toLowerCase(Locale.ROOT).startsWith("uns-")) continue;
            try {
                if(!Version.parse(name.substring(4,name.length()-4)).equals(latest.version())) continue;
            } catch(IllegalStateException ex) {continue;}
            String digest=asset.get("digest").getAsString();
            if(!digest.matches("sha256:[0-9a-fA-F]{64}"))
                throw new IllegalStateException("The release asset has no valid SHA-256 digest.");
            URI download=URI.create(asset.get("browser_download_url").getAsString());
            if(!"https".equalsIgnoreCase(download.getScheme())
                || !"github.com".equalsIgnoreCase(download.getHost()))
                throw new IllegalStateException("The release asset URL is not a trusted GitHub HTTPS URL.");
            long size=asset.get("size").getAsLong();
            if(size<=0 || size>MAX_JAR_SIZE)
                throw new IllegalStateException("The release asset size is outside the allowed range.");
            return new Release(latest.version(),download,digest.substring("sha256:".length()),size);
        }
        throw new IllegalStateException("Latest release is missing "+expectedName+".");
    }

    private static Release downloadAndStage(Path target,Release release)
        throws IOException,InterruptedException {
        while(true) {
        HttpRequest request=HttpRequest.newBuilder(release.downloadUrl()).timeout(Duration.ofMinutes(2))
            .header("Accept","application/octet-stream")
            .header("User-Agent","UNS-Minecraft-Updater")
            .GET().build();
        HttpResponse<byte[]> response=HTTP.send(request,HttpResponse.BodyHandlers.ofByteArray());
        if(response.statusCode()!=200)
            throw new IllegalStateException("GitHub returned HTTP "+response.statusCode()+" for the release JAR.");
        byte[] bytes=response.body();
        if(bytes.length!=release.size())
            throw new IllegalStateException("Downloaded JAR size does not match the release metadata.");
        if(!matchesDigest(bytes,release.sha256()))
            throw new IllegalStateException("Downloaded JAR failed its SHA-256 check.");

        Release newest=findNewestRelease();
        if(newest.version().compareTo(release.version())>0) {release=newest;continue;}
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path staged=target.resolveSibling(target.getFileName()+".uns-updater-"+release.version().text()+".stage");
        Path destination=target.resolveSibling("uns-"+release.version().text()+".jar");
        Files.write(staged,bytes,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE);
        try {
            verifyJar(staged,release.version());
            startInstaller(target,staged,destination);
            Path previousStage=pendingStage;
            pendingStage=staged;
            if(previousStage!=null && !previousStage.equals(staged)) {
                try {Files.deleteIfExists(previousStage);}
                catch(IOException ex) {LOGGER.warn("Could not remove superseded staged update {}",previousStage,ex);}
            }
            return release;
        } catch(IOException | JsonParseException | IllegalArgumentException | IllegalStateException ex) {
            Files.deleteIfExists(staged);
            throw ex;
        }
    }

    }

    private static boolean matchesDigest(byte[] bytes,String expected) {
        try {
            byte[] actual=MessageDigest.getInstance("SHA-256").digest(bytes);
            return MessageDigest.isEqual(HexFormat.of().parseHex(expected),actual);
        } catch(NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.",ex);
        }
    }

    private static void verifyJar(Path jar,Version expectedVersion) throws IOException {
        try(ZipFile zip=new ZipFile(jar.toFile())) {
            var metadata=zip.getEntry("fabric.mod.json");
            if(metadata==null) throw new IllegalStateException("Downloaded file is not an UNS Fabric mod.");
            try(InputStream input=zip.getInputStream(metadata)) {
                JsonObject json=JsonParser.parseString(new String(input.readAllBytes(),StandardCharsets.UTF_8))
                    .getAsJsonObject();
                if(!"uns".equals(json.get("id").getAsString())
                    || !Version.parse(json.get("version").getAsString()).equals(expectedVersion))
                    throw new IllegalStateException("Downloaded JAR identity or version does not match the release.");
            }
        }
    }

    private static synchronized void startInstaller(Path target,Path staged,Path destination) throws IOException {
        Path config=FabricLoader.getInstance().getConfigDir().resolve("uns-updater");
        Files.createDirectories(config);
        Path plan=config.resolve("pending-install.properties");
        java.util.Properties properties=new java.util.Properties();
        properties.setProperty("target",target.toAbsolutePath().toString());
        properties.setProperty("staged",staged.toAbsolutePath().toString());
        properties.setProperty("destination",destination.toAbsolutePath().toString());
        Path temporary=Files.createTempFile(config,"pending-install-",".tmp");
        try {
            try(var output=Files.newOutputStream(temporary)) {properties.store(output,"Latest validated UNS update");}
            Files.move(temporary,plan,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(temporary);}
        if(installerProcess!=null && installerProcess.isAlive()) return;
        Path runtime=config.resolve("standalone-runtime");
        Path helperClass=runtime.resolve("dev/uns/updater/UpdateInstaller.class");
        Files.createDirectories(helperClass.getParent());
        try(InputStream input=UpdateInstaller.class.getResourceAsStream("UpdateInstaller.class")) {
            if(input==null) throw new IOException("Updater installer helper is missing from the updater JAR.");
            Files.copy(input,helperClass,StandardCopyOption.REPLACE_EXISTING);
        }
        String os=System.getProperty("os.name","").toLowerCase(Locale.ROOT);
        boolean windows=os.contains("win");
        Path java=Path.of(System.getProperty("java.home"),"bin",windows?"javaw.exe":"java");
        if(!Files.isRegularFile(java) && windows)
            java=Path.of(System.getProperty("java.home"),"bin","java.exe");
        if(!Files.isRegularFile(java)) throw new IOException("Could not find Java for the update helper.");
        Path log=config.resolve("standalone-updater.log");
        installerProcess=new ProcessBuilder(java.toString(),"-cp",runtime.toString(),UpdateInstaller.class.getName(),
            Long.toString(ProcessHandle.current().pid()),target.toAbsolutePath().toString(),
            staged.toAbsolutePath().toString(),destination.toAbsolutePath().toString(),plan.toAbsolutePath().toString())
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()))
            .start();
    }
}
