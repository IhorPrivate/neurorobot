package ua.nure.neurorobot.worlds.repository;

/**
 * Projection of a {@code world_modules} row that leaves the manifest column unread: the registry compares hashes only.
 */
public interface WorldModuleStamp {

    /**
     * @return lower-case hex SHA-256 stored in {@code content_sha256}
     */
    String getContentSha256();

    /**
     * @return value of the column {@code active}
     */
    boolean isActive();
}
