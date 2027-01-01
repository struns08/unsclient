package dev.uns.client;

import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Checks the port against the supplied source and actual Minecraft bytecode, without launching Minecraft. */
public final class NoFrillsViewmodelVerification {
    private static int checks;
    private static void check(boolean b,String name){checks++;if(!b)throw new AssertionError(name);}
    private static ClassModel model(String name)throws Exception {
        try(var in=NoFrillsViewmodelVerification.class.getClassLoader().getResourceAsStream(name+".class")) {return ClassFile.of().parse(Objects.requireNonNull(in,name).readAllBytes());}
    }
    private static void calls(String owner,String method,String target,String name,int min)throws Exception {
        long count=model(owner).methods().stream().filter(m->m.methodName().stringValue().equals(method)).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
            .filter(e->e instanceof InvokeInstruction i&&i.owner().asInternalName().equals(target)&&i.name().stringValue().equals(name)).count();
        check(count>=min,owner+"."+method+" has mapped call "+name);
    }
    public static void main(String[] args)throws Exception {
        String root="build/nofrills-skyblock/NoFrills-main/src/main/java/nofrills/";
        String source=Files.readString(Path.of(root+"features/general/Viewmodel.java"));
        var defaults=Pattern.compile("Setting(?:Int|Double) (\\w+) = new Setting(?:Int|Double)\\(([-0-9.]+), \"([^\"]+)\"").matcher(source);
        var values=new HashMap<String,Double>();while(defaults.find())values.put(defaults.group(3),Double.parseDouble(defaults.group(2)));
        check(values.size()==Viewmodel.VALUES.size(),"all numeric upstream settings are present");
        for(var v:Viewmodel.VALUES) {
            check(values.containsKey(v.key())&&Math.abs(values.get(v.key())-v.initial())<1e-8,"upstream default "+v.key());
            check(Math.abs(v.at(v.initialIndex())-v.initial())<1e-8,"neutral encoding "+v.key());
            check(Math.abs(v.at(0)-v.min())<1e-8&&Math.abs(v.at(v.steps()-1)-v.max())<1e-8,"range endpoints "+v.key());
        }
        var toggles=Pattern.compile("SettingBool (\\w+) = new SettingBool\\(false, \"([^\"]+)\"").matcher(source);
        var flags=new HashSet<String>();while(toggles.find())flags.add(toggles.group(2));
        check(flags.equals(new HashSet<>(Viewmodel.TOGGLES.stream().map(Viewmodel.Toggle::key).toList())),"all five upstream false-default toggles");
        String gui=Files.readString(Path.of(root+"hud/clickgui/ClickGui.java"));
        var ranges=Pattern.compile("new Slider(?:Double|Int)\\(\"[^\"]+\", ([-0-9.]+), ([-0-9.]+), ([-0-9.]+), Viewmodel\\.(\\w+)").matcher(gui);
        int found=0;
        while(ranges.find()) {
            String key=ranges.group(4);var v=Viewmodel.VALUES.stream().filter(s->s.key().equals(key)).findFirst().orElseThrow();
            check(v.min()==Double.parseDouble(ranges.group(1))&&v.max()==Double.parseDouble(ranges.group(2))&&v.step()==Double.parseDouble(ranges.group(3)),"upstream bounds/step "+key);found++;
        }
        check(found==13,"all upstream numeric control ranges matched");
        String renderer="net/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer";
        calls(renderer,"submitArmWithItem","com/mojang/blaze3d/vertex/PoseStack","pushPose",1);
        calls(renderer,"submitArmWithItem","net/minecraft/client/renderer/item/ItemStackRenderState","submit",1);
        calls(renderer,"renderPlayerArm",renderer,"renderPlayerHand",1);
        calls(renderer,"swingArm","com/mojang/blaze3d/vertex/PoseStack","translate",1);
        calls("net/minecraft/world/entity/LivingEntity","getModifiedSwingDuration","net/minecraft/world/effect/MobEffectUtil","hasDigSpeed",1);
        calls("net/minecraft/world/entity/LivingEntity","getModifiedSwingDuration","net/minecraft/world/entity/LivingEntity","hasEffect",1);
        check(model("net/minecraft/world/entity/LivingEntity$SwingState").methods().stream().filter(m->m.methodName().stringValue().equals("startIfAble")).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
            .anyMatch(e->e instanceof FieldInstruction f&&f.owner().asInternalName().equals("net/minecraft/world/entity/LivingEntity$SwingDescription")&&f.name().stringValue().equals("durationTicks")),"26.3 restart threshold field exists");
        for(String field:List.of("mainHandHeight","offHandHeight","oMainHandHeight","oOffHandHeight"))check(model("net/minecraft/client/player/FirstPersonHandsAndItems").fields().stream().anyMatch(f->f.fieldName().stringValue().equals(field)),"mapped equip field "+field);
        calls("dev/uns/client/mixin/ViewmodelRendererMixin","uns$offset","dev/uns/client/Viewmodel","itemOffset",1);
        calls("dev/uns/client/mixin/ViewmodelRendererMixin","uns$item","dev/uns/client/Viewmodel","rotateAndScale",1);
        calls("dev/uns/client/mixin/ViewmodelSwingStateMixin","uns$fullSwingThreshold","dev/uns/client/mixin/ViewmodelSwingAccessor","uns$viewmodelSwingState",1);
        String mixins=Files.readString(Path.of("src/main/resources/uns.client.mixins.json"));
        for(String obsolete:List.of("HeldItemVisualsMixin","HeldItemEquipMixin","HeldItemMiningMixin","SwingSpeedMixin","AttackClickMixin"))check(!mixins.contains('"'+obsolete+'"'),"old hook removed "+obsolete);
        UiTextVerification.main(args);
        System.out.println("NoFrills Viewmodel parity and mapped hooks: "+checks+" checks passed.");
    }
}
