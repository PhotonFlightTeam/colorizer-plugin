package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import org.photonflight.core.service.PhotonPlugin;

/** Colors point clouds: by what their points are like, around pins, or by changing the colors they have. */
@AutoService(PhotonPlugin.class)
public final class ColorizerPlugin implements PhotonPlugin {

    @Override
    public String getId() {
        return "colorizer-plugin";
    }

    @Override
    public String getName() {
        return "Colorizer";
    }

    @Override
    public String getVersion() {
        return "1.0.0";
    }
}
