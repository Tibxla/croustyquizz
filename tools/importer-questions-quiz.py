#!/usr/bin/env python3
"""
Script d'import de Questions de Quiz pour CroustyQuizz (OpenQuizzDB / JSON -> SQL).
Génère une migration Flyway d'insertion SQL pour alimenter la base de données PostgreSQL.

Conforme à l'ADR 0008 (Questions issues d'OpenQuizzDB, licence CC BY-SA 4.0).
"""

import argparse
import json
import sys
import uuid
from pathlib import Path


MAPPING_DIFFICULTE = {
    "debutant": "FACILE",
    "facile": "FACILE",
    "confirme": "MOYENNE",
    "moyen": "MOYENNE",
    "moyenne": "MOYENNE",
    "expert": "DIFFICILE",
    "difficile": "DIFFICILE",
}


def echapper_sql(texte: str) -> str:
    """Échappe les apostrophes pour PostgreSQL."""
    return texte.replace("'", "''")


def convertir_fichier_openquizzdb(
    chemin_json: Path, categorie: str, difficulte_defaut: str = "MOYENNE"
) -> list[dict]:
    """Convertit un fichier JSON au format OpenQuizzDB en objets Questions vérifiés."""
    with open(chemin_json, "r", encoding="utf-8") as f:
        data = json.load(f)

    categorie_fichier = data.get("categorie-slogan") or categorie
    questions_extraites = []
    quizz_fichiers = data.get("quizz_fichiers", data)
    fr_data = quizz_fichiers.get("fr", quizz_fichiers)

    for niveau_brut, liste_q in fr_data.items():
        if not isinstance(liste_q, list):
            continue
        difficulte = MAPPING_DIFFICULTE.get(niveau_brut.lower(), difficulte_defaut)

        for q in liste_q:
            enonce = (q.get("question") or "").strip()
            propositions = q.get("propositions", [])
            bonne_reponse = (q.get("reponse") or "").strip()
            anecdote = (q.get("anecdote") or "").strip()

            if not enonce or not isinstance(propositions, list) or len(propositions) != 4 or not bonne_reponse:
                continue

            propositions_nettoyees = [str(p).strip() for p in propositions if str(p).strip()]
            if len(propositions_nettoyees) != 4 or len(set(propositions_nettoyees)) != 4:
                continue

            correspondances = [p for p in propositions_nettoyees if p == bonne_reponse]
            if len(correspondances) != 1:
                continue

            q_id = str(uuid.uuid4())
            propositions_avec_ids = []
            prop_juste_id = None

            for texte_prop in propositions_nettoyees:
                p_id = str(uuid.uuid4())
                if texte_prop == bonne_reponse:
                    prop_juste_id = p_id
                propositions_avec_ids.append((p_id, texte_prop))

            questions_extraites.append({
                "id": q_id,
                "enonce": enonce,
                "categorie": categorie_fichier,
                "difficulte": difficulte,
                "proposition_juste_id": prop_juste_id,
                "anecdote": anecdote,
                "propositions": propositions_avec_ids,
            })

    return questions_extraites


def generer_sql(questions: list[dict], titre_migration: str = "import_questions_quiz") -> str:
    """Produit le script SQL d'insertion pour Flyway."""
    lignes = [
        f"-- {titre_migration}",
        "-- Questions issues d'OpenQuizzDB (Philippe Bresoux, https://www.openquizzdb.org), sous licence CC BY-SA 4.0 — partagées dans les mêmes conditions",
        "",
    ]

    for q in questions:
        enonce = echapper_sql(q["enonce"])
        cat = echapper_sql(q["categorie"])
        diff = q["difficulte"]
        p_juste = q["proposition_juste_id"]
        anecdote = f"'{echapper_sql(q['anecdote'])}'" if q.get("anecdote") else "NULL"

        lignes.append(
            f"INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id, anecdote) "
            f"VALUES ('{q['id']}', '{enonce}', '{cat}', '{diff}', '{p_juste}', {anecdote});"
        )
        for p_id, p_texte in q["propositions"]:
            texte = echapper_sql(p_texte)
            lignes.append(
                f"INSERT INTO quiz_proposition (id, question_id, texte) "
                f"VALUES ('{p_id}', '{q['id']}', '{texte}');"
            )
        lignes.append("")

    return "\n".join(lignes)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Importe des fichiers JSON OpenQuizzDB en migration SQL Flyway.")
    parser.add_argument("dossier_json", type=Path, help="Dossier contenant les fichiers JSON")
    parser.add_argument("fichier_sortie_sql", type=Path, help="Chemin du fichier SQL généré")
    parser.add_argument(
        "--difficulte",
        choices=["FACILE", "MOYENNE", "DIFFICILE"],
        default="MOYENNE",
        help="Difficulté par défaut lorsque le fichier ne précise pas debutant/confirme/expert (défaut : MOYENNE)",
    )
    args = parser.parse_args()

    toutes_questions = []
    for fichier in args.dossier_json.glob("*.json"):
        cat_nom = fichier.stem.replace("_", " ").title()
        q_fichier = convertir_fichier_openquizzdb(fichier, cat_nom, args.difficulte)
        toutes_questions.extend(q_fichier)
        print(f"Importé {len(q_fichier)} Questions depuis {fichier.name}")

    sql = generer_sql(toutes_questions)
    args.fichier_sortie_sql.write_text(sql, encoding="utf-8")
    print(f"Fichier SQL généré ({len(toutes_questions)} Questions) : {args.fichier_sortie_sql}")
