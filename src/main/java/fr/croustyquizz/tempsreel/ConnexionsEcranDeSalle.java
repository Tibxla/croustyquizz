package fr.croustyquizz.tempsreel;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import fr.croustyquizz.soiree.RevocationEcranDeSalle;

@Component
class ConnexionsEcranDeSalle {

	private static final Logger JOURNAL = LoggerFactory.getLogger(ConnexionsEcranDeSalle.class);
	private final Map<String, Connexion> connexions = new ConcurrentHashMap<>();

	@SuppressWarnings("PMD.CloseResource") // La session reste ouverte jusqu’à la révocation ou à la déconnexion.
	void associer(SimpMessageHeaderAccessor entetes, UUID installation) {
		WebSocketSession socket = PoigneeDeMainAnimateur.socketDe(entetes);
		if (socket != null) {
			connexions.put(socket.getId(), new Connexion(installation, socket));
		}
	}

	@TransactionalEventListener
	void revoquer(RevocationEcranDeSalle revocation) {
		connexions.forEach((id, connexion) -> {
			if (connexion.installation().equals(revocation.installationId())) {
				try {
					connexion.socket().close(CloseStatus.POLICY_VIOLATION);
				} catch (IOException erreur) {
					JOURNAL.warn("Impossible de fermer la WebSocket d’un Écran révoqué.", erreur);
				}
			}
		});
	}

	@EventListener
	void deconnecter(SessionDisconnectEvent evenement) {
		connexions.remove(evenement.getSessionId());
	}

	private record Connexion(UUID installation, WebSocketSession socket) { }
}
