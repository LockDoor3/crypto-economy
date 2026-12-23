package com.sss.cryptoeconomy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Offline wiring check. Run from the checkout, or pass its root; no game or Forge bootstrap. */
public final class ConfigOwnershipSourceTest {
    private static final String ECO = "cryptoeconomy/";
    private static final String GAMBLING = "gambling/";
    private static final String MINING = "mining/";
    private static final String EXCHANGE = "cryptoexchange/";
    private static final Pattern JAVA_TOKEN = Pattern.compile(
            "\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|//[^\\r\\n]*|/\\*[\\s\\S]*?\\*/"
                    + "|\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*|\\S");
    private static final Pattern MOD_TABLE = Pattern.compile("(?m)^\\h*\\[\\[mods]]\\h*$");
    private static final Pattern BUILDER_INSTANCE = Pattern.compile("new(?:[\\w$]+\\.)*ModConfigSpec\\.Builder\\(");

    private ConfigOwnershipSourceTest() {}

    public static void main(String[] args) throws IOException {
        if (args.length > 1) throw new IllegalArgumentException("Expected zero arguments or the checkout root");
        var root = args.length == 0 ? Path.of(".") : Path.of(args[0]);
        var javaRoot = root.resolve("src/main/java/com/sss");
        var sources = new LinkedHashMap<String, List<String>>();
        try (var files = Files.walk(javaRoot)) {
            for (var file : files.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
                sources.put(javaRoot.relativize(file).toString().replace('\\', '/'), tokens(Files.readString(file)));
            }
        }

        String metadata = Files.readString(root.resolve("src/main/resources/META-INF/neoforge.mods.toml"));
        var table = MOD_TABLE.matcher(metadata);
        check(table.find(), "Missing Forge mod owner in mods.toml");
        String ownerSection = metadata.substring(table.end()).split("(?m)^\\h*\\[\\[", 2)[0];
        check(Pattern.compile("(?m)^\\h*modId\\h*=\\h*\"crypto_economy\"\\h*$").matcher(ownerSection).find(),
                "Forge owner must remain crypto_economy");
        check(Pattern.compile("(?m)^\\h*displayName\\h*=\\h*\"Crypto Economy\"\\h*$").matcher(ownerSection).find(),
                "Incorrect public Forge display name");
        check(!table.find(), "Only one Forge mod owner is allowed");

        var owners = new ArrayList<String>();
        var registrations = new ArrayList<String>();
        var builders = new ArrayList<String>();
        for (var entry : sources.entrySet()) {
            var code = entry.getValue();
            for (int i = 1; i + 1 < code.size(); i++) {
                if (code.get(i - 1).equals("@") && code.get(i).equals("Mod") && code.get(i + 1).equals("("))
                    owners.add(entry.getKey());
                if (code.get(i - 1).equals(".") && code.get(i).equals("registerConfig") && code.get(i + 1).equals("("))
                    registrations.add(entry.getKey());
            }
            var builder = BUILDER_INSTANCE.matcher(String.join("", code));
            while (builder.find()) builders.add(entry.getKey());
        }
        check(owners.equals(List.of(ECO + "CryptoEconomy.java")), "Unexpected @Mod owners: " + owners);
        var shared = ECO + "UnifiedConfig.java";
        check(registrations.equals(List.of(shared, shared)), "Expected exactly two shared config registrations: " + registrations);
        check(builders.equals(List.of(shared, shared)), "Standalone Forge config builders: " + builders);

        String core = compact(sources, ECO + "CryptoEconomy.java");
        require(core, "@Mod(CryptoEconomy.ID)", "Core owner annotation");
        require(core, "StringID=\"crypto_economy\";", "Core registry namespace");
        require(core, "UnifiedConfig.clientBuilder()", "Core client settings must use shared spec");
        for (String module : List.of("CryptoExchange", "Mining", "GamblingApp"))
            require(core, module + ".register(bus);", "Core runtime bootstrap for " + module);
        require(core, "UnifiedConfig.register(container);", "Core constructor must invoke unified registration");

        String unified = compact(sources, shared);
        require(unified, "StringCLIENT_FILE=DIRECTORY+\"/\"+CryptoEconomy.ID+\"-client.toml\";", "crypto_economy-client.toml");
        require(unified, "StringSERVER_FILE=DIRECTORY+\"/\"+CryptoEconomy.ID+\"-server.toml\";", "crypto_economy-server.toml");
        requireOrder(unified, "clientSpec=CLIENT.build();", "loading.registerConfig(ModConfig.Type.CLIENT,clientSpec,CLIENT_FILE);");
        requireOrder(unified, "serverSpec=SERVER.build();", "loading.registerConfig(ModConfig.Type.SERVER,serverSpec,SERVER_FILE);");
        for (String contribution : List.of("LaptopCatalog.contributeConfig();", "Mining.contributeConfigs();",
                "CryptoExchange.contributeConfigs();", "GamblingApp.contributeConfigs();")) {
            requireOrder(unified, contribution, "clientSpec=CLIENT.build();");
            requireOrder(unified, contribution, "serverSpec=SERVER.build();");
        }

        require(compact(sources, ECO + "LaptopCatalog.java"), "UnifiedConfig.serverBuilder()", "Laptop catalogue shared config");
        String mining = compact(sources, MINING + "Mining.java");
        require(mining, "StringID=MiningIds.ID;", "Mining uses the canonical registry namespace");
        String miningIds = compact(sources, MINING + "MiningIds.java");
        require(miningIds, "StringID=CryptoEconomy.ID;", "Mining registers under Crypto Economy");
        require(miningIds, "StringLEGACY_ID=\"project_mining\";", "Mining keeps the old ID for migration");
        require(mining, "Rules.contribute();", "Mining config entry point");
        require(mining, "ITEMS.register(\"configuration_card\",", "Mining configuration card ID");
        require(compact(sources, MINING + "Rules.java"), "UnifiedConfig.serverBuilder()", "Mining rules shared config");

        String gambling = compact(sources, GAMBLING + "GamblingApp.java");
        require(gambling, "StringRESOURCE_ID=\"gambling\";", "Gambling resource namespace");
        require(gambling, "StringLEGACY_ID=\"projecte_gambling\";", "Existing Gambling sound and packet IDs");
        require(gambling, "GamblingConfig.contribute();", "Gambling config entry point");
        require(compact(sources, GAMBLING + "GamblingNetwork.java"),
                "ResourceLocation.fromNamespaceAndPath(GamblingApp.LEGACY_ID,\"main/\"+path)", "Gambling channel name");
        String gamesConfig = compact(sources, GAMBLING + "GamblingConfig.java");
        require(gamesConfig, "UnifiedConfig.serverBuilder()", "Gambling world settings shared config");
        require(gamesConfig, "UnifiedConfig.clientBuilder()", "Gambling client settings shared config");

        String exchange = compact(sources, EXCHANGE + "CryptoExchange.java");
        require(exchange, "StringRESOURCE_ID=\"crypto_exchange\";", "Exchange resource namespace");
        require(exchange, "StringLEGACY_ID=\"projecte_crypto\";", "Existing Exchange menu and packet IDs");
        require(exchange, "ExchangeConfig.contributeConfigs();", "Exchange config entry point");
        require(compact(sources, EXCHANGE + "network/ExchangeWire.java"),
                "ResourceLocation.fromNamespaceAndPath(CryptoExchange.LEGACY_ID,\"exchange_request\")", "Exchange channel name");
        String exchangeConfig = compact(sources, EXCHANGE + "ExchangeConfig.java");
        require(exchangeConfig, "UnifiedConfig.serverBuilder()", "Exchange world settings shared config");
        require(exchangeConfig, "UnifiedConfig.clientBuilder()", "Exchange client settings shared config");
        String ui = compact(sources, EXCHANGE + "client/ExchangePreferences.java");
        require(ui, "ExchangeConfig.readUiPreferences()", "Exchange UI reads only the shared client config");
        require(ui, "ExchangeConfig.writeUiPreferences(", "Exchange UI saves through the shared client config");
        check(!ui.contains("projecte_crypto-client-ui.json") && !ui.contains("FMLPaths.CONFIGDIR")
                        && !ui.contains("Files.write") && !ui.contains("Files.move") && !ui.contains("Files.newOutputStream"),
                "Exchange UI brought back its standalone JSON writer");
        require(compact(sources, EXCHANGE + "economy/EconomyLifecycle.java"),
                ".resolve(com.sss.cryptoeconomy.WorldDataPaths.JOURNAL)", "World wallet journal name is not a config name");
        System.out.println("PASS: one Forge owner, two canonical configs, all module contributions and legacy resource IDs.");
    }

    private static List<String> tokens(String source) {
        var matcher = JAVA_TOKEN.matcher(source);
        var result = new ArrayList<String>();
        while (matcher.find()) {
            String token = matcher.group();
            if (!token.startsWith("//") && !token.startsWith("/*")) result.add(token);
        }
        return result;
    }

    private static String compact(Map<String, List<String>> sources, String path) {
        var found = sources.get(path);
        check(found != null, "Missing source: " + path);
        return String.join("", found);
    }

    private static void require(String code, String snippet, String why) {
        check(code.contains(snippet), why + ": missing " + snippet);
    }

    private static void requireOrder(String code, String first, String second) {
        int before = code.indexOf(first);
        int after = code.indexOf(second);
        check(before >= 0 && after > before, first + " must precede " + second);
    }

    private static void check(boolean ok, String hint) {
        if (!ok) throw new AssertionError(hint);
    }
}
