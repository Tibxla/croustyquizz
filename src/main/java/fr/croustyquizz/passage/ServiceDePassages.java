package fr.croustyquizz.passage;

import static java.time.temporal.ChronoUnit.MICROS;

import fr.croustyquizz.manche.*;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionTemplate;

/** Routes métier des Passages, partagées par le Karaoké et le Freestyle. */
public abstract class ServiceDePassages<R, E> extends ServiceDeManche<R, E> {
    protected final SocleDeManche socle;
    protected final ParticipantsDePassage participants;
    protected final PersistancePassageJpa passages;
    private final PorteeDePassage portee;

    protected ServiceDePassages(FabriqueDeDeroulement<R, E> fabrique, PersistanceDuMode<E> persistance,
            SocleDeManche socle, PorteeDePassage portee, ParticipantsDePassage participants, PersistancePassageJpa passages) {
        super(fabrique, persistance, socle);
        this.socle = socle;
        this.portee = portee;
        this.participants = participants;
        this.passages = passages;
    }

    public abstract ResultatDeCommande inscrire(UUID mancheId, EnvoiDeCommande envoi, CorpsPassage.Inscription corps);

    /** Répercute un départ de Soirée sur la File d’attente, sans envoi ni reçu. */
    @Override public final void retirerJoueurParti(UUID soireeId, UUID mancheId, UUID joueurId) {
        appliquer(soireeId, mancheId, d -> ((DeroulementDePassages) d).retirerJoueurParti(joueurId,
                socle.horloge().maintenant().truncatedTo(MICROS)));
    }

    @Override public ResultatDeCommande demarrer(UUID mancheId, EnvoiDeCommande envoi) {
        verifierEntreePilotage(mancheId, envoi);
        return super.demarrer(mancheId, envoi);
    }
    @Override public ResultatDeCommande piloter(UUID mancheId, EnvoiDeCommande envoi, InterventionDeManche intervention) {
        if (intervention.action() == InterventionDeManche.Action.PASSER_ETAPE
                && !socle.pilotage().estLibreService(envoi.acteur().soireeId())) {
            return piloterFile(mancheId, envoi, () -> super.piloter(mancheId, envoi, intervention));
        }
        verifierEntreePilotage(mancheId, envoi);
        return super.piloter(mancheId, envoi, intervention);
    }
    private void verifierEntreePilotage(UUID mancheId, EnvoiDeCommande envoi) {
        var acteur = envoi.acteur();
        AccesAuxVues.verifierPilotage(acteur, socle.pilotage(), true);
        verifierAcces(acteur, acteur.soireeId(), mancheId);
    }

    protected ResultatDeCommande piloterFile(UUID mancheId, EnvoiDeCommande envoi, Supplier<ResultatDeCommande> commande) {
        verifierEntree(mancheId, envoi, Acteur.Type.ANIMATEUR);
        return commande.get();
    }
    @Override protected Refuse verifierEtat(ManchePersistante manche, boolean demarrage) {
        if (demarrage) { return super.verifierEtat(manche, true); }
        if (manche.getEtat() == EtatManche.PRETE) { throw inactive().exception(); }
        return manche.getEtat() == EtatManche.TERMINEE
                ? new Refuse(409, "ETAT_INCOMPATIBLE", "Cette Manche est terminée.") : null;
    }
    @Override protected Refuse verifierAvantPreparation(ManchePersistante manche, EnvoiDeCommande envoi, boolean demarrage) {
        Refuse etat = verifierEtat(manche, demarrage);
        if (etat != null) { return etat; }
        verifierAcces(envoi.acteur(), manche.getSoireeId(), manche.getMancheId());
        if (!demarrage) {
            verifierActivite(manche.getSoireeId(), manche.getMancheId());
            if (passages.charger(manche.getMancheId()) == null) { return introuvable(); }
        }
        return null;
    }
    @Override protected boolean doitConserverRecu(ResultatDeCommande resultat) {
        return !(resultat instanceof Refuse refus && "ETAPE_INACTIVE".equals(refus.code()));
    }

    public ResultatDeCommande desinscrirePassage(UUID mancheId, UUID passageId, EnvoiDeCommande envoi, CorpsPassage.DesinscriptionPassage corps) {
        verifierEntree(mancheId, envoi, Acteur.Type.JOUEUR);
        socle.verrous().executer(envoi.acteur().soireeId(), () -> { verifierPortee(mancheId, passageId, envoi.acteur(), false); return null; });
        return executer(mancheId, envoi, () -> PreparationDeCommande.prete((d, recueLe) -> {
            verifierPortee(mancheId, passageId, envoi.acteur(), false);
            return d.recevoir(new DesinscrirePassage(envoi.acteur(), recueLe, envoi.envoiId(),
                    new CiblePassage(passageId, corps.numeroModification())));
        }));
    }
    /** Acceptation ou refus de son Invitation par le Joueur invité (#138). */
    public ResultatDeCommande repondreInvitation(UUID mancheId, UUID passageId, EnvoiDeCommande envoi,
            CorpsPassage.ReponseInvitation corps) {
        return socle.verrous().executer(envoi.acteur().soireeId(), () -> {
            verifierEntree(mancheId, envoi, Acteur.Type.JOUEUR);
            verifierPortee(mancheId, passageId, envoi.acteur(), true);
            return executer(mancheId, envoi, () -> PreparationDeCommande.prete((d, recueLe) -> d.recevoir(new RepondreInvitation(
                    envoi.acteur(), recueLe, envoi.envoiId(), new CiblePassage(passageId, corps.numeroModification()), corps.accepte()))));
        });
    }
    public ResultatDeCommande definirAccordEnregistrement(UUID mancheId, UUID passageId, EnvoiDeCommande envoi,
            CorpsPassage.AccordEnregistrement corps) {
        return introuvable();
    }

    public ResultatDeCommande voterPassage(UUID mancheId, UUID passageId, EnvoiDeCommande envoi, CorpsPassage.VotePassage corps) {
        verifierEntree(mancheId, envoi, Acteur.Type.JOUEUR);
        return executer(mancheId, envoi, () -> PreparationDeCommande.prete((d, recueLe) ->
                d.recevoir(new VoterPassage(envoi.acteur(), recueLe, envoi.envoiId(),
                        new CiblePassage(passageId, corps.numeroModification()), corps.note().intValue()))));
    }
    public ResultatDeCommande designerMeilleurInterprete(UUID mancheId, UUID passageId, EnvoiDeCommande envoi,
            CorpsPassage.DesignationMeilleurInterprete corps) {
        verifierEntree(mancheId, envoi, Acteur.Type.JOUEUR);
        return executer(mancheId, envoi, () -> PreparationDeCommande.prete((d, recueLe) ->
                d.recevoir(new DesignerMeilleurInterprete(envoi.acteur(), recueLe, envoi.envoiId(),
                        new CiblePassage(passageId, corps.numeroModification()), corps.interpreteId()))));
    }
    public ResultatDeCommande retirerPassage(UUID mancheId, UUID passageId, EnvoiDeCommande envoi, CorpsPassage.RetraitPassage corps) {
        verifierEntree(mancheId, envoi, Acteur.Type.ANIMATEUR);
        return executer(mancheId, envoi, () -> PreparationDeCommande.prete((d, recueLe) -> d.commander(new RetirerPassage(envoi.acteur(),
                recueLe, envoi.envoiId(), new CiblePassage(passageId, corps.numeroModification())))));
    }
    public ResultatDeCommande deplacerPassage(UUID mancheId, UUID passageId, EnvoiDeCommande envoi, CorpsPassage.PlacementPassage corps) {
        var cible = new CiblePassage(passageId, corps.numeroModification());
        var avant = corps.avant() == null ? null : corps.avant().cible();
        return piloterFile(mancheId, envoi, () -> {
            verifierConflitInterprete(mancheId, passageId, envoi.acteur());
            return executer(mancheId, envoi, () -> {
                verifierOrdreDelegue(mancheId, envoi.acteur(), file -> file.deplacer(cible, corps.tour(), avant));
                return PreparationDeCommande.prete((d, recueLe) -> d.commander(
                        new DeplacerPassage(envoi.acteur(), recueLe, envoi.envoiId(), cible, corps.tour(), avant)));
            });
        });
    }
    public ResultatDeCommande definirPrioritePassage(UUID mancheId, EnvoiDeCommande envoi, CorpsPassage.PrioritePassage corps) {
        var cible = corps.passage().cible();
        return piloterFile(mancheId, envoi, () -> {
            verifierConflitInterprete(mancheId, cible.passageId(), envoi.acteur());
            return executer(mancheId, envoi, () -> {
                verifierOrdreDelegue(mancheId, envoi.acteur(), file -> file.definirPriorite(cible, corps.prioritaire()));
                return PreparationDeCommande.prete((d, recueLe) -> d.commander(
                        new DefinirPrioritePassage(envoi.acteur(), recueLe, envoi.envoiId(), cible, corps.prioritaire())));
            });
        });
    }
    public ResultatDeCommande reglerLimitePassages(UUID mancheId, EnvoiDeCommande envoi, CorpsPassage.LimitePassages corps) {
        verifierEntree(mancheId, envoi, Acteur.Type.ANIMATEUR);
        return executer(mancheId, envoi, () -> PreparationDeCommande.prete((d, recueLe) -> d.commander(new ReglerLimitePassages(envoi.acteur(),
                recueLe, envoi.envoiId(), corps.limitePassagesEnAttente()))));
    }

    public ResultatDeCommande appelerPassage(UUID mancheId, UUID passageId, EnvoiDeCommande envoi, CorpsPassage.AppelPassage corps) {
        return piloterFile(mancheId, envoi, () -> executer(mancheId, envoi, () -> PreparationDeCommande.prete(
                (d, recueLe) -> d.commander(new AppelerPassage(envoi.acteur(), recueLe, envoi.envoiId(),
                        new CiblePassage(passageId, corps.numeroModification()))))));
    }

    public ResultatDeCommande confirmerPresencePassage(UUID mancheId, UUID passageId, EnvoiDeCommande envoi,
            CorpsPassage.ConfirmationPresencePassage corps) {
        Acteur acteur = envoi.acteur();
        verifierEntree(mancheId, envoi, Acteur.Type.JOUEUR);
        lecture(acteur.soireeId(), () -> {
            verifierInterprete(mancheId, passageId, acteur);
            return null;
        });
        return executer(mancheId, envoi, () -> PreparationDeCommande.prete((d, recueLe) -> {
            verifierInterprete(mancheId, passageId, acteur);
            return d.recevoir(new ConfirmerPresencePassage(acteur, recueLe, envoi.envoiId(),
                    new CiblePassage(passageId, corps.numeroModification()), corps.etapeId()));
        }));
    }

    private void verifierInterprete(UUID mancheId, UUID passageId, Acteur acteur) {
        var file = passages.charger(mancheId);
        if (file != null && file.passages().stream().anyMatch(p -> p.id().equals(passageId)
                && !p.interpretes().contains(acteur.identifiant()))) {
            throw introuvable().exception();
        }
    }

    private void verifierConflitInterprete(UUID mancheId, UUID passageId, Acteur acteur) {
        if (acteur.type() == Acteur.Type.JOUEUR && lecture(acteur.soireeId(),
                () -> passages.estInterprete(mancheId, passageId, acteur.identifiant()))) {
            throw conflitInterprete();
        }
    }

    /** Sous le verrou de {@code piloterFile}, après le rejeu éventuel d’un reçu. */
    private void verifierOrdreDelegue(UUID mancheId, Acteur acteur, Function<FileAttente, ResultatFile> commande) {
        if (acteur.type() != Acteur.Type.JOUEUR) { return; }
        var etat = lecture(acteur.soireeId(), () -> passages.charger(mancheId));
        if (etat == null) { return; }
        var file = FileAttente.depuis(etat);
        var ordreAvant = file.ordreEffectif();
        if (!(commande.apply(file) instanceof ResultatFile.Modifiee)) { return; }

        // Parmi les Passages qui précédaient le délégué, le plus reculé suffit à détecter un dépassement.
        var positions = file.positions();
        long dernierePositionAutrui = 0;
        for (Passage passage : ordreAvant) {
            long position = positions.get(passage.id());
            if (passage.interpretes().contains(acteur.identifiant())) {
                if (position < dernierePositionAutrui) { throw conflitInterprete(); }
            } else {
                dernierePositionAutrui = Math.max(dernierePositionAutrui, position);
            }
        }
    }

    private static RuntimeException conflitInterprete() {
        return new Refuse(403, "ACCES_REFUSE", "Tu ne peux pas placer un Passage ni changer sa priorité si tu en es "
                + "Interprète ou si ce changement fait passer un de tes Passages devant celui d’un autre Joueur.").exception();
    }

    protected ResultatDeCommande commander(UUID mancheId, EnvoiDeCommande envoi, Acteur.Type role,
            Function<Instant, CommandeDeManche> commande) {
        verifierEntree(mancheId, envoi, role);
        return executer(mancheId, envoi, () -> PreparationDeCommande.prete(
                (d, recueLe) -> d.commander(commande.apply(recueLe))));
    }

    protected void verifierEntree(UUID mancheId, EnvoiDeCommande envoi, Acteur.Type role) {
        AccesAuxVues.verifier(envoi.acteur(), envoi.acteur().soireeId(), role);
        verifierAcces(envoi.acteur(), envoi.acteur().soireeId(), mancheId);
    }
    protected void verifierAcces(Acteur acteur, UUID soireeId, UUID mancheId) {
        portee.verifier(acteur, soireeId, mancheId);
        if (acteur.type() == Acteur.Type.JOUEUR && !participants.estPresent(soireeId, acteur.identifiant())) {
            throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Manche ou Joueur introuvable.").exception();
        }
    }
    /** Vérifie la portée sur un Passage connu avant tout reçu : invité, ou Interprète pour la désinscription. */
    private void verifierPortee(UUID mancheId, UUID passageId, Acteur acteur, boolean invitationRequise) {
        EtatFileAttente file = passages.charger(mancheId);
        UUID joueur = acteur.identifiant();
        if (file != null && file.passages().stream().anyMatch(p ->
                p.id().equals(passageId) && (invitationRequise || !p.interpretes().contains(joueur)))
                && file.invitations().stream().noneMatch(i -> i.passageId().equals(passageId) && i.inviteId().equals(joueur))) {
            throw introuvable().exception();
        }
    }
    /** Présence de tous les invités, lue sous le verrou de Soirée avant la décision du domaine. */
    protected boolean invitesPresents(UUID soireeId, List<UUID> invites) {
        return invites.stream().allMatch(id -> participants.estPresent(soireeId, id));
    }
    protected void verifierActivite(UUID soireeId, UUID mancheId) {
        if (!portee.estActive(soireeId, mancheId)) { throw inactive().exception(); }
    }
    public <T> T lecture(UUID soireeId, Supplier<T> lire) {
        return socle.verrous().executer(soireeId, () -> new TransactionTemplate(socle.transactions()).execute(s -> lire.get()));
    }
    protected static Refuse introuvable() { return new Refuse(404, "RESSOURCE_INTROUVABLE", "Ressource introuvable."); }
    protected static Refuse inactive() { return new Refuse(409, "ETAPE_INACTIVE", "La Manche n’est pas active."); }
}
