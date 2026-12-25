package dev.dubhe.bonded.config;

/** Server policy controlling when team force-loaded chunks stay ticketed. */
public enum ForceLoadMode {
    /** Keep chunks force-loaded while a team member is online (or within the offline grace timeout). */
    DEFAULT,
    /** Always keep team force-loaded chunks ticketed regardless of online members. */
    ALWAYS,
    /** Disable force-loading across the server. */
    NEVER
}
