package dev.uns.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import com.mojang.renderpearl.api.textures.FilterMode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Loads the wiki's larger pet artwork without blocking the render thread. */
final class PetWikiIcon {
    private static final Identifier TEXTURE=Identifier.fromNamespaceAndPath("uns","pet_wiki_icon");
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private static String requested="",loaded="";
    private static boolean loading;
    private static DynamicTexture texture;

    private PetWikiIcon() {}

    static boolean draw(GuiGraphicsExtractor graphics,String pet,int x,int y,int size) {
        if(pet==null || pet.isBlank()) return false;
        String normalized=pet.trim();
        if(!normalized.equalsIgnoreCase(requested)) request(normalized);
        if(!normalized.equalsIgnoreCase(loaded) || texture==null) return false;
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        graphics.blit(texture.getTextureView(),sampler,x,y,x+size,y+size,0,1,0,1);
        return true;
    }

    private static void request(String pet) {
        requested=pet;loaded="";loading=true;
        String file=pet.trim().replace(' ','_')+"_Pet.png";
        String url="https://hypixelskyblock.minecraft.wiki/images/"+file.replace("%","%25").replace("#","%23");
        CompletableFuture.supplyAsync(()->download(url)).thenAccept(image->Minecraft.getInstance().execute(()->{
            if(!pet.equals(requested)) {if(image!=null) image.close();return;}
            loading=false;
            if(image==null) return;
            if(texture!=null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
            texture=new DynamicTexture(()->"UNS pet wiki icon: "+pet,image);
            Minecraft.getInstance().getTextureManager().register(TEXTURE,texture);
            loaded=pet;
        }));
    }

    private static NativeImage download(String url) {
        try {
            HttpRequest request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("User-Agent","UNS-Client/0.23 (Minecraft pet display)").GET().build();
            HttpResponse<byte[]> response=HTTP.send(request,HttpResponse.BodyHandlers.ofByteArray());
            if(response.statusCode()!=200 || response.body().length>2_000_000) return null;
            return NativeImage.read(response.body());
        } catch(Exception ignored) { return null; }
    }
}
