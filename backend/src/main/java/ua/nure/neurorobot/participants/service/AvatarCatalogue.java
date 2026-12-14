package ua.nure.neurorobot.participants.service;

import java.util.List;
import ua.nure.neurorobot.participants.dto.AvatarOptionsDto;

/** The fixed cosmetic choices of the robot avatar, as the contract lists them (schema {@code AvatarDto}). */
public final class AvatarCatalogue {

    /** Body colours, eye styles and details a pupil may pick on the join screen. */
    public static final AvatarOptionsDto OPTIONS = new AvatarOptionsDto(
            List.of("SKY", "TEAL", "MINT", "VIOLET", "AMBER", "CORAL"),
            List.of("ROUND", "OVAL", "VISOR", "PIXEL"),
            List.of("NONE", "ANTENNA", "STRIPES", "BOLTS"));

    private AvatarCatalogue() {
    }
}
