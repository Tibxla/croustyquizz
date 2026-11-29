package fr.croustyquizz.tempsreel;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Route de pilotage HTTP qui rend un refus explicite au Joueur exclu de cette Soirée en Libre-service. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface GesteLibreService { }
