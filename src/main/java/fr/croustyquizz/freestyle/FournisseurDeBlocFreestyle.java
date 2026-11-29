package fr.croustyquizz.freestyle;

import fr.croustyquizz.manche.DepotDeManches;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.passage.ManchesDePassage;
import fr.croustyquizz.passage.ParticipantsDePassage;
import fr.croustyquizz.tempsreel.FournisseurDeBloc;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class FournisseurDeBlocFreestyle implements FournisseurDeBloc {
    private final DepotDeManches depot;
    private final ObjectProvider<ServiceFreestyle> services;
    private final ParticipantsDePassage participants;
    private final PersistanceFreestyleJpa persistance;
    private final Duration dureeAffichageMoyenne;

    FournisseurDeBlocFreestyle(DepotDeManches depot, ObjectProvider<ServiceFreestyle> services,
            ParticipantsDePassage participants, PersistanceFreestyleJpa persistance,
            @Value("${croustyquizz.passage.dureeAffichageMoyenneSecondes}") long dureeAffichageMoyenneSecondes) {
        this.depot = depot;
        this.services = services;
        this.participants = participants;
        this.persistance = persistance;
        this.dureeAffichageMoyenne = Duration.ofSeconds(dureeAffichageMoyenneSecondes);
    }

    @Override public ModeDeJeu mode() { return ModeDeJeu.FREESTYLE; }

    @Override public Object fournir(UUID soireeId, Destination destination) {
        return preparer(soireeId).apply(destination);
    }

    @Override public Function<Destination, Object> preparer(UUID soireeId) {
        var service = services.getObject();
        return service.lecture(soireeId, () -> {
            var active = ManchesDePassage.active(depot.deLaSoiree(soireeId), mode());
            if (active.isEmpty()) { return destination -> null; }
            var manche = active.get();
            var instantane = (InstantaneFreestyle) service.instantane(soireeId, manche.getMancheId());
            var pseudos = participants.pseudos(soireeId);
            var catalogue = new VuesFreestyle.Catalogue(persistance.instrumentales(soireeId), persistance.lecteurDesigne(soireeId));
            return destination -> VuesFreestyle.projeter(instantane, destination, pseudos, catalogue,
                    manche.getModifieLe(), dureeAffichageMoyenne)
                    .orElse(null);
        });
    }
}
