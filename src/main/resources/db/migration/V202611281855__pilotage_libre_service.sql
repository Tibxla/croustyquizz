alter table soiree drop constraint soiree_pilotage_check;
alter table soiree add constraint soiree_pilotage_check
	check (pilotage in ('MANUEL', 'AUTOMATIQUE', 'LIBRE_SERVICE'));
