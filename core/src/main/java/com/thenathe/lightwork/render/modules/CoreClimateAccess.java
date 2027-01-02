package com.thenathe.lightwork.render.modules;

import com.thenathe.lightwork.api.ClimateAccess;
import com.thenathe.lightwork.render.feature.climate.AlmanacVersion;

final class CoreClimateAccess implements ClimateAccess {
    @Override
    public boolean almanacAtLeast(String version) {
        return AlmanacVersion.atLeast(version);
    }
}
