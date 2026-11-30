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

import fr.croustyquizz.soiree.ExclusionDeJoueur;

/**
 * WebSockets ouvertes par les Manettes, pour fermer celles d'un Joueur exclu après le commit de son Exclusion (#11).
 * La Manette se reconnecte aussitôt, et son CONNECT est refusé avec le code {@code JOUEUR_EXCLU}.
 */
@Component
class SocketsDesManettes {

	private static final Logger JOURNAL = LoggerFactory.getLogger(SocketsDesManettes.class);
	private final Map<String, Socket> sockets = new ConcurrentHashMap<>();

	@SuppressWarnings("PMD.CloseResource") // La session reste ouverte jusqu’à l’Exclusion ou à la déconnexion.
	void associer(SimpMessageHeaderAccessor entetes, UUID joueurId) {
		WebSocketSession socket = PoigneeDeMainAnimateur.socketDe(entetes);
		if (socket != null) {
			sockets.put(socket.getId(), new Socket(joueurId, socket));
		}
	}

	@TransactionalEventListener
	void fermer(ExclusionDeJoueur exclusion) {
		sockets.forEach((id, socket) -> {
			if (socket.joueurId().equals(exclusion.joueurId())) {
				try {
					socket.socket().close(CloseStatus.POLICY_VIOLATION);
				} catch (IOException erreur) {
					JOURNAL.warn("Impossible de fermer la WebSocket d’un Joueur exclu.", erreur);
				}
			}
		});
	}

	@EventListener
	void deconnecter(SessionDisconnectEvent evenement) {
		sockets.remove(evenement.getSessionId());
	}

	private record Socket(UUID joueurId, WebSocketSession socket) { }
}
