-- Banque initiale de 36 Questions de Quiz par thématiques et difficultés
-- Rédigées et vérifiées pour le projet CroustyQuizz (licence MIT du dépôt, ADR 0008)

-- Thématique : Sport
INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('51e278b4-2f6a-42a3-8ae6-5d438ee14da6', 'Quel pays a remporté la Coupe du Monde de football masculin en 2018 ?', 'Sport', 'FACILE', '72b38eab-b02e-4022-bc07-572b38d166d3', 'La France a battu la Croatie 4-2 en finale à Moscou.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('72b38eab-b02e-4022-bc07-572b38d166d3', '51e278b4-2f6a-42a3-8ae6-5d438ee14da6', 'France');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('81516616-049e-46f6-b838-51741e98efa2', '51e278b4-2f6a-42a3-8ae6-5d438ee14da6', 'Brésil');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('875ee7bd-29af-4d8b-915a-963192371ac9', '51e278b4-2f6a-42a3-8ae6-5d438ee14da6', 'Croatie');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('f69ad65d-7a4d-4b04-9fc1-382e07a63576', '51e278b4-2f6a-42a3-8ae6-5d438ee14da6', 'Allemagne');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('55861328-08d4-47c9-84fe-ec561052fbc5', 'Combien de joueurs composent une équipe de basket-ball sur le terrain ?', 'Sport', 'FACILE', '9255e405-b30c-4b73-b9ff-876a247587a0', 'Une équipe compte 5 joueurs sur le terrain et jusqu''à 7 remplaçants.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('9255e405-b30c-4b73-b9ff-876a247587a0', '55861328-08d4-47c9-84fe-ec561052fbc5', '5');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('fd4c225c-6015-467b-a942-17aa1e5bc97e', '55861328-08d4-47c9-84fe-ec561052fbc5', '6');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a022a346-7bf5-4d04-a29f-6616ab9097e5', '55861328-08d4-47c9-84fe-ec561052fbc5', '7');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('da29679b-2e7e-4edd-a511-0bf1a86c6de8', '55861328-08d4-47c9-84fe-ec561052fbc5', '4');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('cb83ddfb-d3f8-4796-8ce6-af0ffa7c2895', 'Sur quelle surface se joue le tournoi de tennis de Roland-Garros ?', 'Sport', 'FACILE', 'fd990366-90bb-48e5-aa05-af7fb3f8cd97', 'Le tournoi parisien est le principal tournoi du Grand Chelem sur terre battue.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('fd990366-90bb-48e5-aa05-af7fb3f8cd97', 'cb83ddfb-d3f8-4796-8ce6-af0ffa7c2895', 'Terre battue');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c90f3d01-87a4-477b-8eaa-e7b9adfec458', 'cb83ddfb-d3f8-4796-8ce6-af0ffa7c2895', 'Gazon');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('0869dc57-41a2-497a-9053-60389b6ba6e1', 'cb83ddfb-d3f8-4796-8ce6-af0ffa7c2895', 'Dur');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('6cbe29d3-ac20-4f73-8912-4d47e8e498be', 'cb83ddfb-d3f8-4796-8ce6-af0ffa7c2895', 'Synthétique');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('744ea37f-e1c5-4a9c-9b77-70dd82961583', 'En quelle année ont eu lieu les premiers Jeux Olympiques modernes à Athènes ?', 'Sport', 'MOYENNE', '7b867416-a757-43a4-a0ee-75c85798efb5', 'Inspirés par Pierre de Coubertin, les JO modernes ont débuté en avril 1896.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('7b867416-a757-43a4-a0ee-75c85798efb5', '744ea37f-e1c5-4a9c-9b77-70dd82961583', '1896');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('186923a1-a077-45a8-bc67-1dff62449a50', '744ea37f-e1c5-4a9c-9b77-70dd82961583', '1900');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('2ba3c633-2809-4cc8-8634-67d3fa502256', '744ea37f-e1c5-4a9c-9b77-70dd82961583', '1924');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('938d49c6-b337-48b4-b59e-4c42545291eb', '744ea37f-e1c5-4a9c-9b77-70dd82961583', '1888');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('23b39d54-94f8-417a-8094-2b140701af64', 'Quel joueur de tennis détient le record de victoires à Roland-Garros ?', 'Sport', 'MOYENNE', 'cfe005bc-3ee6-41d9-85d2-145c78ef6f2c', 'Rafael Nadal a remporté 14 fois le tournoi de Roland-Garros.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('cfe005bc-3ee6-41d9-85d2-145c78ef6f2c', '23b39d54-94f8-417a-8094-2b140701af64', 'Rafael Nadal');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b128f866-1055-4c34-a51b-929057be6d72', '23b39d54-94f8-417a-8094-2b140701af64', 'Roger Federer');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('99e188ab-3ad3-4abe-92ca-29a9f9c494f2', '23b39d54-94f8-417a-8094-2b140701af64', 'Novak Djokovic');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('eee8d148-ef97-4542-9a38-0c42bf1d174b', '23b39d54-94f8-417a-8094-2b140701af64', 'Björn Borg');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('0370fdf3-d09d-418d-9eec-bea2a5218fe9', 'Quel pays a remporté la première Coupe du Monde de football en 1930 ?', 'Sport', 'DIFFICILE', 'e066c4a2-c5a0-414c-a7da-2c6c3b52ed20', 'L''Uruguay a battu l''Argentine 4-2 en finale à Montevideo.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('e066c4a2-c5a0-414c-a7da-2c6c3b52ed20', '0370fdf3-d09d-418d-9eec-bea2a5218fe9', 'Uruguay');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('9538b2a8-6b44-4064-b8e7-f8ece0bb7069', '0370fdf3-d09d-418d-9eec-bea2a5218fe9', 'Argentine');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b629cb07-6c69-4516-88d7-8fe7610e48d6', '0370fdf3-d09d-418d-9eec-bea2a5218fe9', 'Italie');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('07e1d548-95fa-44b7-89fd-3d787d585d01', '0370fdf3-d09d-418d-9eec-bea2a5218fe9', 'Brésil');

-- Thématique : Animé & Manga
INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('8be80d2a-0784-408e-91f4-d48783087a2c', 'Dans quel manga suit-on les aventures de Monkey D. Luffy à la recherche d''un trésor ?', 'Animé & Manga', 'FACILE', 'c19e5646-d98b-4495-b88c-b74f0ff5c2a3', 'One Piece est l''œuvre d''Eiichiro Oda, publiée depuis 1997.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c19e5646-d98b-4495-b88c-b74f0ff5c2a3', '8be80d2a-0784-408e-91f4-d48783087a2c', 'One Piece');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('208a54b5-6f61-4bdc-b24b-1a1e703bff7d', '8be80d2a-0784-408e-91f4-d48783087a2c', 'Naruto');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ffae8478-37d5-4b96-9878-b973c9f93e5d', '8be80d2a-0784-408e-91f4-d48783087a2c', 'Bleach');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('94d769c4-84f3-4d55-b2d8-1cf1fee5e3a7', '8be80d2a-0784-408e-91f4-d48783087a2c', 'Dragon Ball');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('68a82c24-ba3d-4db7-8071-8cadce593155', 'Quel est le nom du renard à neuf queues scellé dans Naruto ?', 'Animé & Manga', 'FACILE', '6f0be30d-f91b-4a52-9628-426b69af34cc', 'Kyûbi (dont le vrai nom est Kurama) est le démon renard scellé en Naruto.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('6f0be30d-f91b-4a52-9628-426b69af34cc', '68a82c24-ba3d-4db7-8071-8cadce593155', 'Kyûbi');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('539898d7-0ed6-431d-bd69-aedbac342f50', '68a82c24-ba3d-4db7-8071-8cadce593155', 'Shukaku');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('00158beb-c8a7-4d32-a60b-bdee26da5c78', '68a82c24-ba3d-4db7-8071-8cadce593155', 'Kurama');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('1b323215-ee31-44c4-bf05-a83c7a6445b2', '68a82c24-ba3d-4db7-8071-8cadce593155', 'Matatabi');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('22bdd4ee-cef5-4f6a-a0b4-47fc5865f7bc', 'Qui est le créateur de Dragon Ball ?', 'Animé & Manga', 'FACILE', '69b6d46c-47fb-4183-820d-880d301c5a6f', 'Akira Toriyama a créé Dragon Ball en 1984, inspiré de la légende du roi singe.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('69b6d46c-47fb-4183-820d-880d301c5a6f', '22bdd4ee-cef5-4f6a-a0b4-47fc5865f7bc', 'Akira Toriyama');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('9778c791-fc49-4b97-b547-4355ef9ba455', '22bdd4ee-cef5-4f6a-a0b4-47fc5865f7bc', 'Eiichiro Oda');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('3f491b54-c5ec-48d0-98c0-623b2c6d93ae', '22bdd4ee-cef5-4f6a-a0b4-47fc5865f7bc', 'Masashi Kishimoto');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c9ee925b-63c7-413d-9a7d-1a8d4e7523a3', '22bdd4ee-cef5-4f6a-a0b4-47fc5865f7bc', 'Osamu Tezuka');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('c1ae0ad7-59fb-4f8e-9608-e4c00e10d43a', 'Dans L''Attaque des Titans, quel est le véritable nom du titan d''Eren Jäger ?', 'Animé & Manga', 'MOYENNE', 'e850508c-33c7-40c9-a340-403395a45b13', 'Shingeki no Kyojin signifie littéralement Le Titan Assaillant.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('e850508c-33c7-40c9-a340-403395a45b13', 'c1ae0ad7-59fb-4f8e-9608-e4c00e10d43a', 'Le Titan Assaillant');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a75bbc93-bf5a-4b84-8354-a3f390ded8c1', 'c1ae0ad7-59fb-4f8e-9608-e4c00e10d43a', 'Le Titan Colossal');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('f72bdfc0-b6bb-4bae-8068-7b823dd1c840', 'c1ae0ad7-59fb-4f8e-9608-e4c00e10d43a', 'Le Titan Cuirassé');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a50cf5f8-4871-413c-b67a-513f7a179d75', 'c1ae0ad7-59fb-4f8e-9608-e4c00e10d43a', 'Le Titan Bestial');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('8eac6b4e-dc0d-48fb-ac8c-bd726c71c0d8', 'Quel réalisateur japonais a fondé le Studio Ghibli avec Isao Takahata ?', 'Animé & Manga', 'MOYENNE', '9022560c-5c51-4ee5-a7fa-e7af238694fb', 'Hayao Miyazaki a réalisé Le Voyage de Chihiro, Princesse Mononoké et Totoro.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('9022560c-5c51-4ee5-a7fa-e7af238694fb', '8eac6b4e-dc0d-48fb-ac8c-bd726c71c0d8', 'Hayao Miyazaki');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c52ef77e-4c07-4edd-944f-2272102603f4', '8eac6b4e-dc0d-48fb-ac8c-bd726c71c0d8', 'Makoto Shinkai');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('818b5593-2a40-4338-ae95-0ecae64e4c58', '8eac6b4e-dc0d-48fb-ac8c-bd726c71c0d8', 'Satoshi Kon');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('47a2165e-9181-4be7-8911-910ae33b494a', '8eac6b4e-dc0d-48fb-ac8c-bd726c71c0d8', 'Mamoru Hosoda');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('2867f479-c30e-44e4-8f4d-506011f12cf7', 'Dans Death Note, comment s''appelle le dieu de la mort (Shinigami) friand de pommes ?', 'Animé & Manga', 'DIFFICILE', 'bfc6ba23-7ada-49dd-a941-a32b933d4b41', 'Ryuk adore les pommes du monde des humains qu''il compare à une addiction.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('bfc6ba23-7ada-49dd-a941-a32b933d4b41', '2867f479-c30e-44e4-8f4d-506011f12cf7', 'Ryuk');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('9e29380a-55a7-4f84-a263-3ac3c6244aed', '2867f479-c30e-44e4-8f4d-506011f12cf7', 'Rem');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('466b4b0e-8064-4da2-aef5-1aadd7964846', '2867f479-c30e-44e4-8f4d-506011f12cf7', 'Sidoh');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a263641a-ddd8-4efe-ad58-c09682d105d5', '2867f479-c30e-44e4-8f4d-506011f12cf7', 'Gelus');

-- Thématique : Musique
INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('aaa1fa9e-045e-4bb3-b78a-593cde22678b', 'Quel groupe de rock britannique a interprété ''Bohemian Rhapsody'' ?', 'Musique', 'FACILE', '73c70811-daeb-4d1c-8aae-cdf0734e7460', 'Freddie Mercury a composé ce chef-d''œuvre sorti en 1975 sur l''album A Night at the Opera.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('73c70811-daeb-4d1c-8aae-cdf0734e7460', 'aaa1fa9e-045e-4bb3-b78a-593cde22678b', 'Queen');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b07a821e-ef57-4ecf-b20b-90304e3c01c7', 'aaa1fa9e-045e-4bb3-b78a-593cde22678b', 'The Beatles');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ac60cdf2-81f8-4a22-91c9-fefcaeea734c', 'aaa1fa9e-045e-4bb3-b78a-593cde22678b', 'The Rolling Stones');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('0bff83e6-6af3-4e40-8e72-0e7651bf6d5b', 'aaa1fa9e-045e-4bb3-b78a-593cde22678b', 'Pink Floyd');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('ed1968c8-342a-4337-a162-58d757b2ac1b', 'Quelle chanteuse française interprète la chanson ''La Vie en rose'' ?', 'Musique', 'FACILE', '08d08bd9-28d2-4195-9d0f-ec56df18b233', 'Sortie en 1947, La Vie en rose est devenue l''emblème de la chanson française dans le monde.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('08d08bd9-28d2-4195-9d0f-ec56df18b233', 'ed1968c8-342a-4337-a162-58d757b2ac1b', 'Édith Piaf');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('f9909230-7c5b-4512-bb5c-75d8412b92f8', 'ed1968c8-342a-4337-a162-58d757b2ac1b', 'Barbara');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('48b17d01-0d70-49ad-a4af-2cc2fbfcbcd9', 'ed1968c8-342a-4337-a162-58d757b2ac1b', 'Dalida');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a2b7c5ce-c664-4e0b-bd9e-a6a2dd02efb8', 'ed1968c8-342a-4337-a162-58d757b2ac1b', 'Juliette Gréco');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('0d9a323f-9de1-4eff-a419-fb1d1b94a1d2', 'Quel instrument à cordes comporte traditionnellement 4 cordes et se joue avec un archet ?', 'Musique', 'FACILE', '08324252-2c9b-4f4c-bfde-8b77f2826901', 'Le violon est le plus petit et le plus aigu des instruments de sa famille.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('08324252-2c9b-4f4c-bfde-8b77f2826901', '0d9a323f-9de1-4eff-a419-fb1d1b94a1d2', 'Violon');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('7e4e08c5-5df4-4465-af2b-08ac01cf9960', '0d9a323f-9de1-4eff-a419-fb1d1b94a1d2', 'Guitare');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('f5420eea-3a90-408a-8df2-a5a6975c4eda', '0d9a323f-9de1-4eff-a419-fb1d1b94a1d2', 'Harpe');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('0d2afd51-9af1-407c-a435-6a7404da650f', '0d9a323f-9de1-4eff-a419-fb1d1b94a1d2', 'Banjo');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('798d4e74-3fd1-4512-9a98-35139f425856', 'Quel rappeur français a sorti l''album culte ''L''École du micro d''argent'' avec son groupe IAM ?', 'Musique', 'MOYENNE', '88fdaa98-f4b0-4a13-b329-28228ca2f14d', 'Sorti en 1997, L''École du micro d''argent d''IAM est l''un des plus grands classiques du rap français.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('88fdaa98-f4b0-4a13-b329-28228ca2f14d', '798d4e74-3fd1-4512-9a98-35139f425856', 'Akhenaton');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ace68565-eea9-4003-95f4-162c26ef23b8', '798d4e74-3fd1-4512-9a98-35139f425856', 'Booba');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('3811cd25-26de-4f4b-b545-ef52ae69f2fd', '798d4e74-3fd1-4512-9a98-35139f425856', 'MC Solaar');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c2096527-7a0b-4832-b47f-192ab581c4b1', '798d4e74-3fd1-4512-9a98-35139f425856', 'Kery James');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('dae8f24b-102c-49c2-953b-478d2936cc25', 'Combien de symphonies Ludwig van Beethoven a-t-il composées ?', 'Musique', 'MOYENNE', 'b0827857-61e8-43ad-9878-9326799918b7', 'Sa 9e symphonie comprend l''Ode à la joie, devenu l''hymne européen.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b0827857-61e8-43ad-9878-9326799918b7', 'dae8f24b-102c-49c2-953b-478d2936cc25', '9');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('462ae878-e51f-4a86-99f6-e4a11d3a8b35', 'dae8f24b-102c-49c2-953b-478d2936cc25', '7');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('f62cc070-3a7c-42e7-9d90-b02e844b1e94', 'dae8f24b-102c-49c2-953b-478d2936cc25', '11');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('fea5152d-4d16-47ea-b1c6-ac6be2448e5f', 'dae8f24b-102c-49c2-953b-478d2936cc25', '5');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('e1f3a2cf-86a3-4638-ad7c-836c06ce49bb', 'En quelle année s''est déroulé le festival légendaire de Woodstock ?', 'Musique', 'DIFFICILE', '0bdf5c7c-4470-4aee-9583-555f211fda8f', 'Le festival de Woodstock a rassemblé près de 500 000 personnes en août 1969.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('0bdf5c7c-4470-4aee-9583-555f211fda8f', 'e1f3a2cf-86a3-4638-ad7c-836c06ce49bb', '1969');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('8c7e4523-d5b0-4dbd-83cb-8b279eb0fe70', 'e1f3a2cf-86a3-4638-ad7c-836c06ce49bb', '1967');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('241af23b-1793-4664-83b0-f4c8c9b9b427', 'e1f3a2cf-86a3-4638-ad7c-836c06ce49bb', '1971');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('8d105ae3-6b55-4ec1-a894-e9a4b36815ad', 'e1f3a2cf-86a3-4638-ad7c-836c06ce49bb', '1965');

-- Thématique : Histoire & Politique
INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('16d5aba9-2f81-43a1-90fc-a924096a124d', 'En quelle année la prise de la Bastille a-t-elle eu lieu lors de la Révolution française ?', 'Histoire & Politique', 'FACILE', '9b269f23-5efc-4c9a-923c-7026f66d2b93', 'Le 14 juillet 1789 marque le début de la fin de l''Ancien Régime.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('9b269f23-5efc-4c9a-923c-7026f66d2b93', '16d5aba9-2f81-43a1-90fc-a924096a124d', '1789');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('defa2d08-c1ed-4f2a-b442-b781362ee099', '16d5aba9-2f81-43a1-90fc-a924096a124d', '1792');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('979d9968-6f50-4689-9008-94f1beac069b', '16d5aba9-2f81-43a1-90fc-a924096a124d', '1785');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b7bc9807-8807-422e-a646-247105ce2e1c', '16d5aba9-2f81-43a1-90fc-a924096a124d', '1804');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('e8547f30-d6dc-4844-b7bb-d47288a7f319', 'Qui fut le premier président de la Ve République française en 1958 ?', 'Histoire & Politique', 'FACILE', '1a0088ce-8a79-4d9e-a530-8b7f129a907d', 'Le général de Gaulle a instauré la constitution de la Ve République en 1958.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('1a0088ce-8a79-4d9e-a530-8b7f129a907d', 'e8547f30-d6dc-4844-b7bb-d47288a7f319', 'Charles de Gaulle');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('df08241c-9356-445a-9809-40631a215e09', 'e8547f30-d6dc-4844-b7bb-d47288a7f319', 'Georges Pompidou');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('338fa89d-9283-4b98-8207-52912557c574', 'e8547f30-d6dc-4844-b7bb-d47288a7f319', 'François Mitterrand');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('54bfd588-d471-4481-b6e0-307cb0e13312', 'e8547f30-d6dc-4844-b7bb-d47288a7f319', 'Vincent Auriol');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('12dec0d1-0e83-41ed-8f46-5deb7f5ca803', 'Dans quel pays se trouvent les célèbres pyramides de Gizeh ?', 'Histoire & Politique', 'FACILE', '30e09685-01ad-4caa-9eb7-6e910a84a460', 'La grande pyramide de Khéops est la seule des sept merveilles du monde antique encore debout.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('30e09685-01ad-4caa-9eb7-6e910a84a460', '12dec0d1-0e83-41ed-8f46-5deb7f5ca803', 'Égypte');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('abbcd91a-f440-464f-a79e-a464a16159d3', '12dec0d1-0e83-41ed-8f46-5deb7f5ca803', 'Grèce');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ce7fa67a-a5e5-40ec-bd04-1e65b29b2976', '12dec0d1-0e83-41ed-8f46-5deb7f5ca803', 'Mexique');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('97780295-ef0f-4bea-b4dd-217a24b11681', '12dec0d1-0e83-41ed-8f46-5deb7f5ca803', 'Pérou');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('37b0f718-9e88-4220-9b14-c0dd68191c17', 'Quel traité signé en 1992 a donné naissance à l''Union européenne ?', 'Histoire & Politique', 'MOYENNE', '8d55bf9c-78b6-418c-96d8-f888c2b1738c', 'Le traité de Maastricht a également posé les bases de la monnaie unique européenne, l''euro.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('8d55bf9c-78b6-418c-96d8-f888c2b1738c', '37b0f718-9e88-4220-9b14-c0dd68191c17', 'Le traité de Maastricht');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('bc320d00-73f6-4da2-8f70-07e542b307e1', '37b0f718-9e88-4220-9b14-c0dd68191c17', 'Le traité de Rome');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('00631b60-e877-4c61-a3a0-c25edc4aeb17', '37b0f718-9e88-4220-9b14-c0dd68191c17', 'Le traité de Versailles');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('721c6e44-2e1d-4156-a72e-98d6afb43251', '37b0f718-9e88-4220-9b14-c0dd68191c17', 'Le traité de Lisbonne');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('8d3a6f44-84bb-4eee-b5dc-defad203743b', 'Combien de républiques la France a-t-elle connues au total jusqu''à aujourd''hui ?', 'Histoire & Politique', 'MOYENNE', '0ed43290-0598-40c6-ac69-08dd8de1d423', 'La France est actuellement sous le régime de la Cinquième République depuis 1958.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('0ed43290-0598-40c6-ac69-08dd8de1d423', '8d3a6f44-84bb-4eee-b5dc-defad203743b', '5');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('01a5b16d-d7ea-4265-9846-0f9ecf3079ac', '8d3a6f44-84bb-4eee-b5dc-defad203743b', '4');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('fa4435dd-d40d-49a9-97d9-38d54d796ed8', '8d3a6f44-84bb-4eee-b5dc-defad203743b', '6');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('e393c610-0c4a-4d40-8153-ce1ee7e6d356', '8d3a6f44-84bb-4eee-b5dc-defad203743b', '3');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('aff9a30b-0add-4886-a724-e70c8bdcd3e8', 'En quelle année le droit de vote a-t-il été accordé aux femmes en France ?', 'Histoire & Politique', 'DIFFICILE', '61327fe0-6efe-4651-8463-005bfaac81db', 'L''ordonnance du 21 avril 1944 du gouvernement provisoire du général de Gaulle a accordé le droit de vote aux femmes.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('61327fe0-6efe-4651-8463-005bfaac81db', 'aff9a30b-0add-4886-a724-e70c8bdcd3e8', '1944');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('3e953161-27fd-4eff-b71b-5b4631fea8c3', 'aff9a30b-0add-4886-a724-e70c8bdcd3e8', '1936');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('fcebffac-41c7-4048-8db7-97e23d851a30', 'aff9a30b-0add-4886-a724-e70c8bdcd3e8', '1948');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('dd4d8264-ab70-4cf7-a22a-541732cdb0d1', 'aff9a30b-0add-4886-a724-e70c8bdcd3e8', '1919');

-- Thématique : Cinéma & Séries
INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('c9f2c581-0fc9-4a9e-b1ce-5434e5fdadf8', 'Dans la saga Star Wars, qui est le père de Luke Skywalker ?', 'Cinéma & Séries', 'FACILE', '9aae40aa-bb71-4908-aff2-63b2c27a19fd', 'Dans L''Empire contre-attaque (1980), Dark Vador révèle : ''Je suis ton père''.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('9aae40aa-bb71-4908-aff2-63b2c27a19fd', 'c9f2c581-0fc9-4a9e-b1ce-5434e5fdadf8', 'Dark Vador');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a69f142d-565b-47a7-8d68-f1289f43f618', 'c9f2c581-0fc9-4a9e-b1ce-5434e5fdadf8', 'Obi-Wan Kenobi');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('51b8b765-ebac-4490-bc6a-6d32fc46c8f2', 'c9f2c581-0fc9-4a9e-b1ce-5434e5fdadf8', 'Yoda');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('5bbe6b4f-a092-41c2-ad67-6c545e7f5341', 'c9f2c581-0fc9-4a9e-b1ce-5434e5fdadf8', 'L''Empereur Palpatine');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('b3b3b860-f2af-4294-b725-ae2aa43e3839', 'Quel réalisateur a signé Jurassic Park, E.T. et La Liste de Schindler ?', 'Cinéma & Séries', 'FACILE', 'd08b5757-fab0-4eb9-abbf-74648416606c', 'Steven Spielberg est l''un des cinéastes les plus influents de l''histoire du cinéma.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('d08b5757-fab0-4eb9-abbf-74648416606c', 'b3b3b860-f2af-4294-b725-ae2aa43e3839', 'Steven Spielberg');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('5dbe2806-a7f0-41d9-9971-2c59c04342db', 'b3b3b860-f2af-4294-b725-ae2aa43e3839', 'George Lucas');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a73453c0-1a1b-4c51-8d17-5f5e0dac1396', 'b3b3b860-f2af-4294-b725-ae2aa43e3839', 'James Cameron');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('843a94b4-b4c1-43eb-bb41-b5829762e6d6', 'b3b3b860-f2af-4294-b725-ae2aa43e3839', 'Martin Scorsese');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('30cd4f58-c063-4222-b568-6b85b4c4899f', 'Dans quelle ville américaine se déroule l''essentiel de la série Friends ?', 'Cinéma & Séries', 'FACILE', '92220dc4-5292-48d1-a768-151b12532d94', 'Les six amis passent la majeure partie de leur temps au Central Perk à Manhattan.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('92220dc4-5292-48d1-a768-151b12532d94', '30cd4f58-c063-4222-b568-6b85b4c4899f', 'New York');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c71f449c-0c5e-4f99-b6f8-65bb8b4598da', '30cd4f58-c063-4222-b568-6b85b4c4899f', 'Los Angeles');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b1754471-43f4-40c1-b5b6-f12be332973d', '30cd4f58-c063-4222-b568-6b85b4c4899f', 'Chicago');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('bccef9da-1652-48e0-834b-843299e2bd08', '30cd4f58-c063-4222-b568-6b85b4c4899f', 'Boston');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('59dfb32a-ac7e-4b2d-8254-0d6edec18213', 'Combien d''Oscars le film Titanic de James Cameron a-t-il remportés en 1998 ?', 'Cinéma & Séries', 'MOYENNE', '08f2693f-a0b7-4252-8169-030c5bae77d1', 'Titanic partage le record historique de 11 Oscars avec Ben-Hur et Le Retour du Roi.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('08f2693f-a0b7-4252-8169-030c5bae77d1', '59dfb32a-ac7e-4b2d-8254-0d6edec18213', '11');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('6c344bcb-c9ba-4091-9de8-cacedeabb465', '59dfb32a-ac7e-4b2d-8254-0d6edec18213', '9');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ddeba09a-6c14-4cc1-aa99-a321221be722', '59dfb32a-ac7e-4b2d-8254-0d6edec18213', '12');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('4dd58601-cced-4c22-8395-4bef51663d22', '59dfb32a-ac7e-4b2d-8254-0d6edec18213', '8');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('833d8abc-cb38-48fc-bcee-7057a70555b5', 'Dans Breaking Bad, quelle matière Walter White enseigne-t-il au lycée avant de fabriquer de la méthamphétamine ?', 'Cinéma & Séries', 'MOYENNE', '7267fe29-337f-4987-a881-a22a97949d11', 'Walter White est un professeur de chimie surqualifié diagnostiqué d''un cancer du poumon.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('7267fe29-337f-4987-a881-a22a97949d11', '833d8abc-cb38-48fc-bcee-7057a70555b5', 'La chimie');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('3a22bcf7-8220-47b1-b085-2319b91c17ef', '833d8abc-cb38-48fc-bcee-7057a70555b5', 'La physique');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('92493d72-81f7-4808-8c43-2a455d238794', '833d8abc-cb38-48fc-bcee-7057a70555b5', 'La biologie');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c1b47e00-87f0-4c6b-8e00-57866571cfc6', '833d8abc-cb38-48fc-bcee-7057a70555b5', 'Les mathématiques');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('28c29412-2dbd-4014-8907-6a90ff88f844', 'Quel acteur interprète le rôle principal dans le film ''Le Parrain'' de 1972 ?', 'Cinéma & Séries', 'DIFFICILE', 'ad6ab374-5f2b-47be-84cb-e652a94d3047', 'Marlon Brando a remporté l''Oscar du meilleur acteur pour son incarnation de Don Vito Corleone.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ad6ab374-5f2b-47be-84cb-e652a94d3047', '28c29412-2dbd-4014-8907-6a90ff88f844', 'Marlon Brando');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b51fc463-3473-45a0-9699-4719029febf9', '28c29412-2dbd-4014-8907-6a90ff88f844', 'Al Pacino');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a49e3787-8e0e-47f0-88e1-cb8c16e9fbef', '28c29412-2dbd-4014-8907-6a90ff88f844', 'Robert De Niro');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('e035329a-5319-4d64-8a8d-6ae39df1578d', '28c29412-2dbd-4014-8907-6a90ff88f844', 'Joe Pesci');

-- Thématique : Culture générale
INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('41e2c410-0667-49f3-b2a7-cf53248e247b', 'Quelle est la capitale de l''Australie ?', 'Culture générale', 'FACILE', '20e26a49-a8e5-4611-8c2a-093056469499', 'Canberra a été choisie comme compromis entre Sydney et Melbourne en 1908.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('20e26a49-a8e5-4611-8c2a-093056469499', '41e2c410-0667-49f3-b2a7-cf53248e247b', 'Canberra');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('42793db0-b9a5-4027-80a8-2e38cd57e3d5', '41e2c410-0667-49f3-b2a7-cf53248e247b', 'Sydney');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ce177a2b-63d5-4361-b842-f190fa5e5063', '41e2c410-0667-49f3-b2a7-cf53248e247b', 'Melbourne');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b3fb3c8b-df43-4539-a4b3-8c798ff75daa', '41e2c410-0667-49f3-b2a7-cf53248e247b', 'Brisbane');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('226d901a-40de-40e3-a6be-1b37a6652277', 'Quelle planète du système solaire est la plus proche du Soleil ?', 'Culture générale', 'FACILE', '4857a071-970f-4721-b25d-59f0f9870041', 'Mercure orbite autour du Soleil en seulement 88 jours terrestres.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('4857a071-970f-4721-b25d-59f0f9870041', '226d901a-40de-40e3-a6be-1b37a6652277', 'Mercure');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('e560f836-d875-41dc-a73f-8b34173d7dfe', '226d901a-40de-40e3-a6be-1b37a6652277', 'Vénus');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('77afaac5-5219-4d69-b511-8fee641e7ca1', '226d901a-40de-40e3-a6be-1b37a6652277', 'Mars');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('60547e72-8840-4891-a4fa-13dc6a7c1d02', '226d901a-40de-40e3-a6be-1b37a6652277', 'Jupiter');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('56011065-723b-4829-93b2-d11e4a460116', 'Combien de couleurs composent un arc-en-ciel traditionnel selon Isaac Newton ?', 'Culture générale', 'FACILE', 'b9e9c5cd-f0b0-4bbf-9245-651dffe50ef9', 'Rouge, orange, jaune, vert, bleu, indigo et violet.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('b9e9c5cd-f0b0-4bbf-9245-651dffe50ef9', '56011065-723b-4829-93b2-d11e4a460116', '7');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('1f89c2b5-64bc-4eb2-a743-f7241ddbc956', '56011065-723b-4829-93b2-d11e4a460116', '6');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c9d0c462-36c4-4ca1-a0b5-b43c513fb651', '56011065-723b-4829-93b2-d11e4a460116', '5');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ff2b62ad-5772-4c44-ba15-196cd5609556', '56011065-723b-4829-93b2-d11e4a460116', '8');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('cd780540-56bb-4a4a-806f-ef4d11781779', 'Quel élément chimique a pour symbole ''Au'' dans le tableau périodique ?', 'Culture générale', 'MOYENNE', '91e2f779-f189-4ac1-a505-d112527622d1', 'Le symbole Au vient du mot latin ''aurum'' qui signifie or.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('91e2f779-f189-4ac1-a505-d112527622d1', 'cd780540-56bb-4a4a-806f-ef4d11781779', 'L''or');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('4f1e032c-e67a-402c-95c9-fd9dcf6984aa', 'cd780540-56bb-4a4a-806f-ef4d11781779', 'L''argent');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('c7ce5850-2529-42a3-a9e5-a246b7164342', 'cd780540-56bb-4a4a-806f-ef4d11781779', 'L''aluminium');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('15841141-0b09-4e66-9c79-c5cd429c7844', 'cd780540-56bb-4a4a-806f-ef4d11781779', 'Le cuivre');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('f9bafc8b-3468-4836-ae8a-ebb6069555ed', 'Qui a peint La Joconde, exposée au musée du Louvre à Paris ?', 'Culture générale', 'MOYENNE', '5cd7e82f-aaa1-41fe-87b2-3c7a3faa4c30', 'Léonard de Vinci a commencé ce portrait de Mona Lisa au début du XVIe siècle.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('5cd7e82f-aaa1-41fe-87b2-3c7a3faa4c30', 'f9bafc8b-3468-4836-ae8a-ebb6069555ed', 'Léonard de Vinci');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('5d1b5f81-b3cf-4cca-b46b-b3c12702542b', 'f9bafc8b-3468-4836-ae8a-ebb6069555ed', 'Michel-Ange');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('d939e938-5d80-43de-9b6b-27c2c1ccf7a4', 'f9bafc8b-3468-4836-ae8a-ebb6069555ed', 'Raphaël');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('96292d51-2654-4ae9-9425-3b8774e81adf', 'f9bafc8b-3468-4836-ae8a-ebb6069555ed', 'Botticelli');

INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) VALUES ('eb5a20e1-fea5-4b2e-b210-b26711bb1cdc', 'Quel est le plus grand désert chaud du monde ?', 'Culture générale', 'DIFFICILE', 'a41378f6-2181-46eb-aaeb-057268ffbf29', 'Avec environ 9 millions de km², le Sahara couvre une grande partie de l''Afrique du Nord.');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('a41378f6-2181-46eb-aaeb-057268ffbf29', 'eb5a20e1-fea5-4b2e-b210-b26711bb1cdc', 'Le Sahara');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('79d48aa2-a321-4119-b09a-cefcd582036e', 'eb5a20e1-fea5-4b2e-b210-b26711bb1cdc', 'Le désert de Gobi');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('ad40b79f-04d8-469b-9559-c5824a867005', 'eb5a20e1-fea5-4b2e-b210-b26711bb1cdc', 'Le désert du Kalahari');
INSERT INTO quiz_proposition (id, question_id, texte) VALUES ('0a8fd7f2-cbd0-43ce-9108-924b0ab76579', 'eb5a20e1-fea5-4b2e-b210-b26711bb1cdc', 'Le désert d''Arabie');
