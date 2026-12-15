# Limite de report — 0.8.7

Le plafond pour chaque report et modification d’échéance est de 71 h 30. Un ancien raccourci supérieur est ramené à 4 290 minutes et affiché « 71 h 30 ». Les limites plus courtes d’expiration des notifications restent prioritaires.

Les tests automatisés vérifient l’acceptation du maximum, le refus au-delà, la limite liée à l’expiration, le calendrier et l’ancien bouton de 3 jours. Sur le Galaxy S23 FE, une notification Fictives a disparu après une demande de 71 h 30, est apparue dans la liste des notifications reportées avec l’échéance correspondante et est revenue après une demande de retour anticipé. Le retour naturel après 71 h 30 n’a pas été observé pendant cet essai.
