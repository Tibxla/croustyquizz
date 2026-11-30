package fr.croustyquizz.quiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

class SourceDeQuestionsJdbcTest {

	@Test
	void retourneVideSiNombreDemandeInferieurOuEgalAZero() {
		JdbcClient jdbc = mock(JdbcClient.class);
		SourceDeQuestionsJdbc source = new SourceDeQuestionsJdbc(jdbc);

		assertThat(source.tirer(List.of("Sport"), Difficulte.FACILE, 0)).isEmpty();
		assertThat(source.tirer(List.of("Sport"), Difficulte.FACILE, -1)).isEmpty();
		verifyNoInteractions(jdbc);
	}
}
