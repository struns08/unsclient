package dev.uns.client.dungeon;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.Objects;

public final class DungeonStabilityVerification {
    private static int checks;
    private static void call(String owner,String method,String target,String name)throws Exception{
        try(var stream=DungeonStabilityVerification.class.getClassLoader().getResourceAsStream(owner+".class")){
            var model=ClassFile.of().parse(Objects.requireNonNull(stream).readAllBytes());checks++;
            if(model.methods().stream().filter(m->m.methodName().stringValue().equals(method)).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
                .noneMatch(e->e instanceof InvokeInstruction i && i.owner().asInternalName().equals(target) && i.name().stringValue().equals(name)))throw new AssertionError(owner+"."+method+" must use "+target+"."+name);
        }
    }
    public static void main(String[] args)throws Exception{
        call("dev/uns/client/dungeon/DungeonManager","tick","dev/uns/client/dungeon/DungeonSessionState","update");
        call("dev/uns/client/dungeon/DungeonManager","reset","dev/uns/client/dungeon/DungeonSessionState","clear");
        call("dev/uns/client/dungeon/DungeonSecrets","actionBar","dev/uns/client/dungeon/SecretCountRules","accept");
        call("dev/uns/client/DungeonTools","tick","dev/uns/client/dungeon/DungeonManager","tick");
        call("dev/uns/client/dungeon/DungeonManager","tick","dev/uns/client/dungeon/DungeonContextRules","classify");
        call("dev/uns/client/dungeon/DungeonRun","update","dev/uns/client/dungeon/DungeonRunSignals","update");
        call("dev/uns/client/dungeon/DungeonRun","chat","dev/uns/client/dungeon/DungeonRunSignals","finishMessage");
        call("dev/uns/client/DungeonTerminals","update","dev/uns/client/TerminalSelectionRules","startsWith");
        DungeonSessionStateTest.main(args);SecretCountRulesTest.main(args);
        DungeonContextRulesTest.main(args);DungeonRunSignalsTest.main(args);dev.uns.client.TerminalSelectionRulesTest.main(args);
        System.out.println("Dungeon stability integration: "+checks+" checks passed.");
    }
}
