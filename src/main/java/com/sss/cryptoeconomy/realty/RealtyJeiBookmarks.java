package com.sss.cryptoeconomy.realty;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

/** Optional client bridge to the bookmark API shipped with recent JEI 1.20.1 builds. */
final class RealtyJeiBookmarks {
    record Result(boolean available, int added, int existing, int skipped) {}
    private record Api(Object ingredients, Object bookmarks, Method typed, Method contains, Method add) {}
    private RealtyJeiBookmarks() {}

    static boolean isLoaded() { return ModList.get().isLoaded("jei"); }

    private static Api bind() throws ReflectiveOperationException {
        var internal=Class.forName("mezz.jei.common.Internal");
        var runtime=(Optional<?>)internal.getMethod("getOptionalJeiRuntime").invoke(null);
        if(runtime.isEmpty())return null;
        var runtimeType=Class.forName("mezz.jei.api.runtime.IJeiRuntime");
        var ingredients=runtimeType.getMethod("getIngredientManager").invoke(runtime.get());
        var bookmarks=runtimeType.getMethod("getBookmarkManager").invoke(runtime.get());
        var ingredientType=Class.forName("mezz.jei.api.runtime.IIngredientManager");
        var bookmarkType=Class.forName("mezz.jei.api.runtime.IBookmarkManager");
        var typedType=Class.forName("mezz.jei.api.ingredients.ITypedIngredient");
        return new Api(ingredients,bookmarks,ingredientType.getMethod("createTypedIngredient",Object.class),
                bookmarkType.getMethod("contains",typedType),bookmarkType.getMethod("add",typedType));
    }

    static Result add(Collection<Item> items) {
        if(!isLoaded())return new Result(false,0,0,0);
        Api api;
        try { api=bind(); }
        catch(ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return new Result(false,0,0,0);
        }
        if(api==null)return new Result(false,0,0,0);
        int added=0,existing=0,skipped=0;
        for(var item:items) {
            try {
                var typed=(Optional<?>)api.typed().invoke(api.ingredients(),new ItemStack(item));
                if(typed.isEmpty())skipped++;
                else if(Boolean.TRUE.equals(api.contains().invoke(api.bookmarks(),typed.get())))existing++;
                else if(Boolean.TRUE.equals(api.add().invoke(api.bookmarks(),typed.get())))added++;
                else skipped++;
            } catch(ReflectiveOperationException | LinkageError | RuntimeException unsupported) { skipped++; }
        }
        return new Result(true,added,existing,skipped);
    }
}
