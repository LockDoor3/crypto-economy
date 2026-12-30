package com.sss.cryptoeconomy;

import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/** Native 26.3 function-based GameTests (no obsolete annotation registration). */
@EventBusSubscriber(modid=CryptoEconomy.ID)
public final class TeamFixtureTests {
    private interface CheckedTest { void run(GameTestHelper h)throws Exception; }
    private static Consumer<GameTestHelper> run(CheckedTest test){
        return h->{try{test.run(h);}catch(Exception ex){h.fail(ex.toString());}};
    }
    private static ResourceKey<Consumer<GameTestHelper>> key(String name){
        return ResourceKey.create(Registries.TEST_FUNCTION,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,name));
    }
    @SubscribeEvent public static void functions(RegisterEvent event){
        event.register(Registries.TEST_FUNCTION,register->{
            register.register(key("teams_membership"),run(TeamMembershipGameTest::realPeersMembershipAndReload));
            register.register(key("teams_wire"),run(TeamMembershipGameTest::realLaptopSessionScopesInvitation));
            register.register(key("teams_research"),run(TeamResearchGameTest::nativeSharedResearch));
            register.register(key("teams_shop_wallet"),run(TeamWalletGameTest::nativeSharedShop));
            register.register(key("teams_exchange"),run(com.sss.cryptoexchange.economy.TeamExchangeGameTest::nativeSharedExchange));
            register.register(key("teams_services"),run(com.sss.cryptoexchange.economy.TeamServicesGameTest::nativeSharedServices));
            register.register(key("teams_chat"),run(TeamChatGameTest::nativeChatInvite));
            register.register(key("teams_solo"),run(TeamSoloGameTest::nativePrivateMode));
            register.register(key("teams_recovery"),run(TeamRecoveryGameTest::nativeInterruptedMembershipWrite));
            register.register(key("teams_merge_recovery"),run(TeamMergeRecoveryGameTest::nativeInterruptedMerge));
            register.register(key("teams_hover_privacy"),run(TeamBalanceHoverGameTest::nativeHoverPrivacy));
            register.register(key("teams_hover_revocation"),run(TeamBalanceHoverGameTest::nativeHoverRevocation));
            register.register(key("teams_creation_private"),run(TeamCreationGameTest::nativeInitialPrivateSettings));
            register.register(key("teams_creation_shared"),run(TeamCreationGameTest::nativeInitialSharedInvite));
        });
    }
    @SubscribeEvent public static void tests(RegisterGameTestsEvent event){
        Holder<TestEnvironmentDefinition<?>> environment=event.registerEnvironment(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_fixture"),new TestEnvironmentDefinition.AllOf());
        for(String name:new String[]{"teams_membership","teams_wire","teams_research","teams_shop_wallet","teams_exchange","teams_chat","teams_services"}){
            event.registerTest(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,name),
                new FunctionGameTestInstance(key(name),new TestData<>(environment,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"empty"),600,1,true)));
        }
        Holder<TestEnvironmentDefinition<?>> solo=event.registerEnvironment(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_solo_fixture"),new TestEnvironmentDefinition.AllOf());
        event.registerTest(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_solo"),
            new FunctionGameTestInstance(key("teams_solo"),new TestData<>(solo,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"empty"),600,1,true)));
        Holder<TestEnvironmentDefinition<?>> recovery=event.registerEnvironment(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_recovery_fixture"),new TestEnvironmentDefinition.AllOf());
        event.registerTest(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_recovery"),
            new FunctionGameTestInstance(key("teams_recovery"),new TestData<>(recovery,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"empty"),600,1,true)));
        Holder<TestEnvironmentDefinition<?>> mergeRecovery=event.registerEnvironment(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_merge_recovery_fixture"),new TestEnvironmentDefinition.AllOf());
        event.registerTest(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_merge_recovery"),
            new FunctionGameTestInstance(key("teams_merge_recovery"),new TestData<>(mergeRecovery,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"empty"),600,1,true)));
        Holder<TestEnvironmentDefinition<?>> hover=event.registerEnvironment(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_hover_fixture"),new TestEnvironmentDefinition.AllOf());
        event.registerTest(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_hover_privacy"),
            new FunctionGameTestInstance(key("teams_hover_privacy"),new TestData<>(hover,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"empty"),600,1,true)));
        Holder<TestEnvironmentDefinition<?>> revocation=event.registerEnvironment(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_hover_revocation_fixture"),new TestEnvironmentDefinition.AllOf());
        event.registerTest(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_hover_revocation"),
            new FunctionGameTestInstance(key("teams_hover_revocation"),new TestData<>(revocation,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"empty"),600,1,true)));
        Holder<TestEnvironmentDefinition<?>> creation=event.registerEnvironment(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams_creation_fixture"),new TestEnvironmentDefinition.AllOf());
        for(String name:new String[]{"teams_creation_private","teams_creation_shared"}){
            event.registerTest(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,name),
                new FunctionGameTestInstance(key(name),new TestData<>(creation,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"empty"),600,1,true)));
        }
    }
}
