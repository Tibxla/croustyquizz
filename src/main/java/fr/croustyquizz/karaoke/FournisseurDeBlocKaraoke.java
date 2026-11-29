package fr.croustyquizz.karaoke;

import fr.croustyquizz.manche.*;
import fr.croustyquizz.passage.ParticipantsDePassage;
import fr.croustyquizz.tempsreel.FournisseurDeBloc;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.ObjectProvider;

/** Projection de la seule Manche Karaoké active, sous le verrou de l'assembleur. */
public final class FournisseurDeBlocKaraoke implements FournisseurDeBloc {
    private final DepotDeManches depot;
    private final ObjectProvider<ServiceKaraoke> service;
    private final ParticipantsDePassage participants;
    private final ProprietesKaraoke proprietes;
    private final ProprietesSourceKaraoke source;
    private final CatalogueDeBase bibliotheque;
    private final CatalogueKaraokeSql catalogue;
    public FournisseurDeBlocKaraoke(DepotDeManches depot, ObjectProvider<ServiceKaraoke> service,
            ParticipantsDePassage participants, ProprietesKaraoke proprietes, ProprietesSourceKaraoke source,
            CatalogueDeBase bibliotheque, CatalogueKaraokeSql catalogue) {
        this.depot = depot; this.service = service; this.participants = participants;
        this.proprietes = proprietes; this.source = source; this.bibliotheque = bibliotheque; this.catalogue = catalogue;
    }
    @Override public ModeDeJeu mode() { return ModeDeJeu.KARAOKE; }
    @Override public Object fournir(UUID soireeId, Destination destination) {
        return preparer(soireeId).apply(destination);
    }
    @Override public Function<Destination, Object> preparer(UUID soireeId) {
        var active = depot.deLaSoiree(soireeId).stream().filter(m -> m.getMode() == mode()
                && (m.getEtat() == EtatManche.EN_COURS || m.getEtat() == EtatManche.EN_PAUSE)).findFirst();
        if (active.isEmpty()) { return destination -> null; }
        var karaoke = service.getObject();
        var mancheId = active.get().getMancheId();
        var instantane = (InstantaneKaraoke) karaoke.instantane(soireeId, mancheId);
        var accords = karaoke.accordsEnregistrement(soireeId, mancheId);
        var pseudos = participants.pseudos(soireeId);
        var maintenant = active.get().getModifieLe();
        return destination -> VuesKaraoke.projeter(instantane, destination, pseudos, maintenant, proprietes, source, bibliotheque, accords,
                () -> new VuesKaraoke.CataloguePourConsole(catalogue.suggestions(soireeId), catalogue.favoris(soireeId)));
    }
}
