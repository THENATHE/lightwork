package com.thenathe.headroom.entity;

import org.jspecify.annotations.Nullable;

/** On what the game submits for an entity: which model it belongs to, if somebody asked for that. */
public interface ModelSubmit {
    DrawnModels.@Nullable Model headroom$model();
}
