alter table campagne_sms
	add column erreurs_execution integer not null default 0 check (erreurs_execution >= 0),
	drop constraint campagne_sms_etat_check,
	add constraint campagne_sms_etat_check check (etat in ('PROGRAMMEE', 'EN_COURS', 'TERMINEE', 'ECHOUEE'));

drop index campagne_sms_a_traiter;
create index campagne_sms_a_traiter on campagne_sms (envoi_prevu_le, id) where etat in ('PROGRAMMEE', 'EN_COURS');
