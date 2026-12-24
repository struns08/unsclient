package dev.uns.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo;

/** Reads the SkyBlock API recipe repository and registers item ingredients for the recipe views. */
final class RecipeBrowserData {
    record Ingredient(String id, ItemStack stack, int count, String type) {}
    record Recipe(String type, List<Ingredient> ingredients, int seconds, int outputCount) {
        long batches(long requested) {return 1+(Math.max(1,requested)-1)/outputCount;}
    }

    private static Object api;
    private static Method crafting, forge;
    private static final Map<String,List<Recipe>> CACHE=new HashMap<>();

    private RecipeBrowserData() {}

    static List<Recipe> recipes(String id) {
        if(id==null || id.isBlank()) return List.of();
        List<Recipe> cached=CACHE.get(id);
        if(cached!=null) return cached;
        List<Recipe> result=new ArrayList<>(2);
        Object craft=call(recipeMethod("getCraftingRecipe"),api,id);
        if(craft!=null) result.add(read(craft,"Crafting",0));
        Object forged=call(recipeMethod("getForgeRecipe"),api,id);
        if(forged!=null) result.add(read(forged,"Forge",number(call(method(forged.getClass(),"time"),forged))));
        List<Recipe> recipes=List.copyOf(result);
        CACHE.put(id,recipes);
        return recipes;
    }

    static boolean hasRecipe(String id) {return !recipes(id).isEmpty();}

    private static Recipe read(Object value,String type,int seconds) {
        List<Ingredient> ingredients=new ArrayList<>();
        Object raw=call(method(value.getClass(),"inputs"),value);
        if(raw instanceof Iterable<?> inputs) for(Object input:inputs) {
            if(input==null) continue;
            String kind=string(call(method(input.getClass(),"type"),input));
            int count=Math.max(1,number(call(method(input.getClass(),"count"),input)));
            String id="";
            if("item".equalsIgnoreCase(kind)) id=string(call(method(input.getClass(),"id"),input));
            ItemStack stack=id.isBlank()?ItemStack.EMPTY:SkyBlockItemsRepo.INSTANCE.getItemStackOrDefault(id);
            ingredients.add(new Ingredient(id,stack,count,kind));
        }
        Object result=call(method(value.getClass(),"result"),value);
        int outputCount=result==null?1:Math.max(1,number(call(method(result.getClass(),"count"),result)));
        return new Recipe(type,List.copyOf(ingredients),seconds,outputCount);
    }

    private static Method recipeMethod(String name) {
        try {
            if(api==null) {
                Class<?> type=Class.forName("tech.thatgravyboat.skyblockapi.api.remote.RepoRecipeAPI");
                api=type.getField("INSTANCE").get(null);
            }
            Method cached="getCraftingRecipe".equals(name)?crafting:forge;
            if(cached!=null) return cached;
            Method method=api.getClass().getMethod(name,String.class);
            if("getCraftingRecipe".equals(name)) crafting=method; else forge=method;
            return method;
        } catch(ReflectiveOperationException|LinkageError ignored) {return null;}
    }

    private static Method method(Class<?> type,String name) {
        try {return type.getMethod(name);} catch(ReflectiveOperationException ignored) {return null;}
    }

    private static Object call(Method method,Object receiver,Object... args) {
        if(method==null||receiver==null) return null;
        try {return method.invoke(receiver,args);} catch(ReflectiveOperationException|LinkageError ignored) {return null;}
    }

    private static int number(Object value) {return value instanceof Number n?n.intValue():0;}
    private static String string(Object value) {return value instanceof String s?s:"";}
}
