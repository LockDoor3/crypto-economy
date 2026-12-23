package com.sss.cryptoeconomy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.List;
import java.util.Set;

final class MissingUsdtReport {
    static final String RELATIVE_PATH="crypto_economy/reports/missing_usdt.json";
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    private MissingUsdtReport(){}

    static List<String> missingIds(Collection<String> registered,Set<String> priced){
        return registered.stream().filter(id->!id.equals("minecraft:air")&&!priced.contains(id))
                .distinct().sorted().toList();
    }

    static void write(Path world,List<String> missing) throws IOException{
        Path output=world.resolve(RELATIVE_PATH);
        Path dir=output.getParent();
        Files.createDirectories(dir);
        var root=new JsonObject();
        root.addProperty("missing_count",missing.size());
        var ids=new JsonArray();
        missing.forEach(ids::add);
        root.add("items",ids);
        Path temporary=Files.createTempFile(dir,"missing-usdt-",".tmp");
        try{
            Files.writeString(temporary,JSON.toJson(root)+"\n",StandardCharsets.UTF_8);
            try{
                Files.move(temporary,output,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }catch(AtomicMoveNotSupportedException notAtomic){
                Files.move(temporary,output,StandardCopyOption.REPLACE_EXISTING);
            }
        }finally{
            Files.deleteIfExists(temporary);
        }
    }
}
