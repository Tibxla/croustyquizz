alter table soiree add column heure_fin timestamptz;

-- Une Soirée peut expirer en préparation, sans avoir reçu de code.
alter table soiree
	drop constraint soiree_code_des_l_ouverture,
	add constraint soiree_code_des_l_ouverture
		check (etat = 'TERMINEE' or ((etat = 'PREPARATION') = (code_acces is null)));

create index soiree_heure_fin_active on soiree (heure_fin)
	where heure_fin is not null and etat <> 'TERMINEE';
