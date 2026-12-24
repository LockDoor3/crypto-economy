package com.sss.cryptoeconomy;

import java.nio.file.*;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

public final class CursorEscrowJournalTest {
    private static int cases;
    private static void ok(boolean v,String m){if(!v)throw new AssertionError(m);cases++;}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("eco-cursor-evidence-");
        try{
            UUID actor=UUID.randomUUID(),token=UUID.randomUUID();
            var journal=new CursorEscrowJournal(root,actor);
            var stack=new CompoundTag();stack.putString("id","minecraft:stone");stack.putInt("count",16);
            var intent=journal.begin(token,stack);
            ok(intent!=null&&intent.equals(journal.read()),"durable initial evidence");
            Path active=root.resolve("shop-cursor-escrow").resolve(actor.toString()).resolve("active.nbt");
            byte[] pristine=Files.readAllBytes(active);
            Files.write(active,java.util.Arrays.copyOf(pristine,pristine.length-4));
            boolean truncated=false;try{journal.read();}catch(java.io.IOException refused){truncated=true;}
            ok(truncated,"truncated gzip trailer rejected");
            var corrupt=pristine.clone();corrupt[corrupt.length-8]^=1;Files.write(active,corrupt);
            boolean damaged=false;try{journal.read();}catch(java.io.IOException refused){damaged=true;}
            ok(damaged,"corrupted gzip checksum rejected");
            Files.write(active,pristine);
            ok(intent.equals(journal.read()),"fixture exact evidence restored");
            ok(!CursorEscrowJournal.deliverable(intent,CursorEscrowJournal.marker(intent,CursorEscrowJournal.Phase.RESERVED)),"intent cannot issue");
            ok(journal.begin(UUID.randomUUID(),stack)==null,"no overwrite unresolved intent");
            var held=journal.transition(intent,CursorEscrowJournal.Phase.HELD_NATIVE,-1);
            ok(held!=null&&held.stack().equals(stack),"exact held proof");
            ok(!CursorEscrowJournal.deliverable(held,CursorEscrowJournal.marker(held,CursorEscrowJournal.Phase.HELD_NATIVE)),"hard crash never auto issues held witness");
            ok(journal.transition(intent,CursorEscrowJournal.Phase.RELEASE_INTENT,-1)==null,"stale/replayed phase refused");
            var release=journal.transition(held,CursorEscrowJournal.Phase.RELEASE_INTENT,-1);
            ok(!CursorEscrowJournal.deliverable(release,CursorEscrowJournal.marker(held,CursorEscrowJournal.Phase.HELD_NATIVE)),"release intent not recoverable");
            var observed=journal.transition(release,CursorEscrowJournal.Phase.RELEASE_OBSERVED,-1);
            ok(observed!=null&&!CursorEscrowJournal.deliverable(observed,null),"external release never auto issues");
            var again=journal.begin(UUID.randomUUID(),stack);
            ok(again!=null&&journal.archiveCount()==1,"retain immutable prior external evidence");
            held=journal.transition(again,CursorEscrowJournal.Phase.HELD_NATIVE,-1);
            var reserve=journal.transition(held,CursorEscrowJournal.Phase.RESERVE_INTENT,-1);
            ok(!CursorEscrowJournal.deliverable(reserve,CursorEscrowJournal.marker(reserve,CursorEscrowJournal.Phase.RESERVED)),"disconnect reserve intent not sufficient");
            var reserved=journal.transition(reserve,CursorEscrowJournal.Phase.RESERVED,-1);
            ok(CursorEscrowJournal.deliverable(reserved,CursorEscrowJournal.marker(reserved,CursorEscrowJournal.Phase.RESERVED)),"confirmed clean reserve and exact marker");
            var mismatch=CursorEscrowJournal.marker(reserved,CursorEscrowJournal.Phase.RESERVED);mismatch.getCompoundOrEmpty("Stack").putInt("count",17);
            ok(!CursorEscrowJournal.deliverable(reserved,mismatch),"exact stack including count");
            var delivery=journal.transition(reserved,CursorEscrowJournal.Phase.DELIVERY_INTENT,5);
            ok(delivery!=null&&!CursorEscrowJournal.deliverable(delivery,CursorEscrowJournal.marker(reserved,CursorEscrowJournal.Phase.RESERVED)),"interrupted delivery never issues twice");
            ok(journal.transition(reserved,CursorEscrowJournal.Phase.DELIVERY_INTENT,6)==null,"duplicate delivery refused");
            var done=journal.transition(delivery,CursorEscrowJournal.Phase.RELEASED,5);
            ok(done!=null&&!CursorEscrowJournal.deliverable(done,CursorEscrowJournal.marker(reserved,CursorEscrowJournal.Phase.RESERVED)),"terminal is nonspendable");
            var orphan=journal.begin(UUID.randomUUID(),stack);
            var disputed=journal.transition(orphan,CursorEscrowJournal.Phase.DISPUTED,-1);
            ok(disputed!=null&&journal.begin(UUID.randomUUID(),stack)==null,"disputed exact record cannot be overwritten");
            ok(disputed.stack().equals(stack),"disputed retains exact item data");
            ok(journal.beginDisputedDelivery(token,1)==null&&journal.acknowledgePresent(token)==null,"wrong operator token refused");
            var manual=journal.beginDisputedDelivery(disputed.token(),1);
            ok(manual!=null&&journal.beginDisputedDelivery(disputed.token(),2)==null,"manual issuance intent admitted once");
            var failed=journal.transition(manual,CursorEscrowJournal.Phase.DISPUTED,1);
            ok(failed!=null&&journal.beginDisputedDelivery(disputed.token(),2)==null,"ambiguous delivery never reissued");
            ok(journal.acknowledgePresent(failed.token())!=null&&journal.acknowledgePresent(failed.token())==null,"exact acknowledge terminal once");
            var untouched=journal.begin(UUID.randomUUID(),stack);
            ok(untouched!=null&&journal.transition(untouched,CursorEscrowJournal.Phase.RELEASED,-1)!=null,"verified no-sale witness can retire");
            ok(journal.archiveTokens().equals(java.util.List.of(token))&&observed.equals(journal.readArchive(token)),
                    "operator can inspect exact archived receipt");
            ok(journal.promoteObserved(UUID.randomUUID())==null,"unknown archive token refused");
            var promoted=journal.promoteObserved(token);
            ok(promoted!=null&&promoted.phase()==CursorEscrowJournal.Phase.DISPUTED&&promoted.stack().equals(stack)
                    &&journal.readArchive(token)==null&&journal.archiveCount()==0,"atomic archive promotion consumes sole exact evidence");
            ok(journal.promoteObserved(token)==null,"cannot promote same disputed token twice");
            var archivedDelivery=journal.beginDisputedDelivery(token,7);
            ok(archivedDelivery!=null&&journal.transition(archivedDelivery,CursorEscrowJournal.Phase.RELEASED,7)!=null
                    &&journal.promoteObserved(token)==null&&journal.beginDisputedDelivery(token,8)==null,"promoted archive retires after unique delivery");
            var duplicateIntent=journal.begin(UUID.randomUUID(),stack);
            var duplicateRelease=journal.transition(duplicateIntent,CursorEscrowJournal.Phase.RELEASE_INTENT,-1);
            var duplicateObserved=journal.transition(duplicateRelease,CursorEscrowJournal.Phase.RELEASE_OBSERVED,-1);
            Path archive=active.resolveSibling("observed-"+duplicateObserved.token()+".nbt");
            byte[] observedBytes=Files.readAllBytes(active);
            // Crash immediately after archive copy, before replacing active.
            Files.copy(active,archive);
            ok(journal.readArchive(duplicateObserved.token()).equals(duplicateObserved),"exact duplicated archive fixture");
            var duplicateDisputed=journal.transition(duplicateObserved,CursorEscrowJournal.Phase.DISPUTED,-1);
            ok(duplicateDisputed!=null&&!Files.exists(archive),"ordinary recovery consumes stale exact archive copy before granting");
            ok(journal.acknowledgePresent(duplicateDisputed.token())!=null,"disputed duplicate acknowledged without issue");
            Files.write(archive,observedBytes); // stale terminal copy cannot become a fresh claim
            ok(journal.promoteObserved(duplicateDisputed.token())==null,"terminal active rejects stale archive replay");
            var conflictIntent=journal.begin(UUID.randomUUID(),stack);
            ok(conflictIntent!=null&&!Files.exists(archive),"new intent retires only exact stale archive of terminal receipt");
            var conflictRelease=journal.transition(conflictIntent,CursorEscrowJournal.Phase.RELEASE_INTENT,-1);
            var conflictObserved=journal.transition(conflictRelease,CursorEscrowJournal.Phase.RELEASE_OBSERVED,-1);
            var blocking=journal.begin(UUID.randomUUID(),stack);
            ok(blocking!=null&&journal.promoteObserved(conflictObserved.token())==null
                    &&conflictObserved.equals(journal.readArchive(conflictObserved.token())),"unresolved active receipt blocks archive promotion");
            ok(journal.transition(blocking,CursorEscrowJournal.Phase.RELEASED,-1)!=null,"fixture closes untouched conflict");
            var observedPromoted=journal.promoteObserved(conflictObserved.token());
            ok(observedPromoted!=null&&journal.acknowledgePresent(observedPromoted.token())!=null
                    &&journal.archiveTokens().isEmpty(),"confirmed-present archived reconciliation retires without item grant");
            var directIntent=journal.begin(UUID.randomUUID(),stack);
            var directRelease=journal.transition(directIntent,CursorEscrowJournal.Phase.RELEASE_INTENT,-1);
            var directObserved=journal.transition(directRelease,CursorEscrowJournal.Phase.RELEASE_OBSERVED,-1);
            var directPromotion=journal.promoteObserved(directObserved.token());
            ok(directPromotion!=null&&journal.acknowledgePresent(directPromotion.token())!=null
                    &&journal.promoteObserved(directObserved.token())==null,"active observed receipt may be explicitly reconciled once");
            System.out.println("Cursor escrow journal: "+cases+" durable state and nonissuance checks passed.");
        }finally{
            try(var paths=Files.walk(root)){for(Path p:paths.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
