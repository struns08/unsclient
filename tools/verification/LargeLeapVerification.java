package dev.uns.client.dungeon;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.Objects;

public final class LargeLeapVerification {
    private static int checks;
    private static ClassModel model(String owner)throws Exception {
        try(var in=LargeLeapVerification.class.getClassLoader().getResourceAsStream(owner+".class")) {
            return ClassFile.of().parse(Objects.requireNonNull(in,owner).readAllBytes());
        }
    }
    private static void call(String owner,String method,String target,String name)throws Exception {
        checks++;
        if(model(owner).methods().stream().filter(m->m.methodName().stringValue().equals(method)).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
            .noneMatch(e->e instanceof InvokeInstruction i&&i.owner().asInternalName().equals(target)&&i.name().stringValue().equals(name)))throw new AssertionError(owner+"."+method+" must call "+name);
    }
    private static void method(String owner,String name,String descriptor)throws Exception {
        checks++;
        if(model(owner).methods().stream().noneMatch(m->m.methodName().stringValue().equals(name)&&m.methodType().stringValue().equals(descriptor)))throw new AssertionError("Missing mapped hook "+owner+"."+name);
    }
    public static void main(String[] args)throws Exception {
        call("dev/uns/client/mixin/ContainerScreenMixin","uns$largeLeap","dev/uns/client/dungeon/DungeonMenus","replaceLeapRender");
        call("dev/uns/client/mixin/LeapBackgroundMixin","uns$largeLeapBackground","dev/uns/client/dungeon/DungeonMenus","largeLeap");
        call("dev/uns/client/dungeon/DungeonMenus","replaceLeapRender","dev/uns/client/dungeon/DungeonMenus","update");
        call("dev/uns/client/dungeon/DungeonMenus","replaceLeapRender","dev/uns/client/dungeon/DungeonMap","drawLargeLeap");
        call("dev/uns/client/dungeon/DungeonMenus","leapTo","dev/uns/client/mixin/ContainerSlotClickAccessor","uns$slotClicked");
        call("dev/uns/client/dungeon/DungeonMenus","install","net/fabricmc/fabric/api/client/screen/v1/ScreenKeyboardEvents","allowKeyPress");
        call("dev/uns/client/dungeon/DungeonMenus","install","net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents","allowMouseScroll");
        call("dev/uns/client/mixin/SackMouseMixin","uns$sackClick","dev/uns/client/dungeon/DungeonMenus","mouseButton");
        method("net/minecraft/client/gui/screens/inventory/ContainerScreen","extractBackground","(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V");
        method("net/minecraft/client/gui/screens/inventory/AbstractContainerScreen","extractRenderState","(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V");
        LeapMenuRulesTest.main(args);
        System.out.println("Large Spirit Leap integration: "+checks+" checks passed.");
    }
}
