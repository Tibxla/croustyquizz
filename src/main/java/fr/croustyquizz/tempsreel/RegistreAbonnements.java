package fr.croustyquizz.tempsreel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import fr.croustyquizz.manche.Acteur;

import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/** Barrière d'installation effective, indépendante du registre interne du broker. */
@Component
public final class RegistreAbonnements implements ExecutorChannelInterceptor {
	private final Map<String, Map<UUID, Abonnement>> connexions = new HashMap<>();

	@Override
	public synchronized Message<?> beforeHandle(Message<?> message, MessageChannel canal, MessageHandler gestionnaire) {
		if (gestionnaire instanceof SimpleBrokerMessageHandler
				&& SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) == SimpMessageType.CONNECT) {
			String connexion = SimpMessageHeaderAccessor.getSessionId(message.getHeaders());
			connexions.putIfAbsent(connexion, new HashMap<>());
		}
		return message;
	}

	@Override
	public synchronized void afterMessageHandled(Message<?> message, MessageChannel canal,
			MessageHandler gestionnaire, Exception erreur) {
		if (!(gestionnaire instanceof SimpleBrokerMessageHandler) || erreur != null) {
			return;
		}
		String connexion = SimpMessageHeaderAccessor.getSessionId(message.getHeaders());
		SimpMessageType type = SimpMessageHeaderAccessor.getMessageType(message.getHeaders());
		if (type == SimpMessageType.DISCONNECT) {
			connexions.remove(connexion);
			return;
		}
		Map<UUID, Abonnement> abonnements = connexions.get(connexion);
		String identifiant = SimpMessageHeaderAccessor.getSubscriptionId(message.getHeaders());
		if (abonnements == null || identifiant == null) {
			return;
		}
		UUID abonnement;
		try {
			abonnement = UUID.fromString(identifiant);
		} catch (IllegalArgumentException invalide) {
			return; // Les anciens clients sans UUID ne disposent pas de capture synchronisée.
		}
		if (type == SimpMessageType.SUBSCRIBE) {
			String destination = SimpMessageHeaderAccessor.getDestination(message.getHeaders());
			if (destination != null && destination.startsWith("/topic/")) {
				var acteur = message.getHeaders().get(ControleAccesStomp.ACTEUR_ABONNE, Acteur.class);
				abonnements.putIfAbsent(abonnement, new Abonnement(destination, acteur));
			}
		} else if (type == SimpMessageType.UNSUBSCRIBE) {
			abonnements.remove(abonnement);
		}
	}

	/** Un UUID identifie une seule connexion vivante et exactement cette destination. */
	public synchronized boolean estInstalle(UUID abonnementId, String destination) {
		var installation = abonnementUnique(abonnementId);
		return installation != null && destination.equals(installation.getValue().destination());
	}

	/** La barrière métier exige aussi le même Acteur que la connexion STOMP. */
	public synchronized boolean estInstalle(UUID abonnementId, String destination, Acteur acteur) {
		return connexionInstallee(abonnementId, destination, acteur) != null;
	}

	synchronized String connexionInstallee(UUID abonnementId, String destination, Acteur acteur) {
		var installation = abonnementUnique(abonnementId);
		if (installation == null) {
			return null;
		}
		var abonnement = installation.getValue();
		return destination.equals(abonnement.destination()) && acteur.equals(abonnement.acteur())
				? installation.getKey() : null;
	}

	private Map.Entry<String, Abonnement> abonnementUnique(UUID abonnementId) {
		Map.Entry<String, Abonnement> trouve = null;
		for (var connexion : connexions.entrySet()) {
			Abonnement candidat = connexion.getValue().get(abonnementId);
			if (candidat != null) {
				if (trouve != null) {
					return null;
				}
				trouve = Map.entry(connexion.getKey(), candidat);
			}
		}
		return trouve;
	}

	@EventListener
	@Order(0)
	public synchronized void deconnecter(SessionDisconnectEvent evenement) {
		connexions.remove(evenement.getSessionId());
	}

	private record Abonnement(String destination, Acteur acteur) { }
}
