package com.ssasr.cms.audit;

/** The values of {@code audit_log.action} and {@code entity_type}. */
public final class AuditActions {

  private AuditActions() {}

  // sessions
  public static final String LOGIN = "LOGIN";
  public static final String LOGIN_FAILED = "LOGIN_FAILED";
  public static final String TOKEN_REUSE = "TOKEN_REUSE";
  public static final String PASSWORD_CHANGE = "PASSWORD_CHANGE";

  // users
  public static final String USER_CREATE = "USER_CREATE";
  public static final String USER_UPDATE = "USER_UPDATE";
  public static final String USER_DEACTIVATE = "USER_DEACTIVATE";
  public static final String USER_ACTIVATE = "USER_ACTIVATE";
  public static final String PASSWORD_RESET = "PASSWORD_RESET";
  public static final String BOOTSTRAP_ADMIN = "BOOTSTRAP_ADMIN";

  // content (used from task 7 and 6)
  public static final String CREATE = "CREATE";
  public static final String UPDATE = "UPDATE";
  public static final String PUBLISH = "PUBLISH";
  public static final String UNPUBLISH = "UNPUBLISH";
  public static final String ARCHIVE = "ARCHIVE";
  public static final String RESTORE = "RESTORE";
  public static final String DELETE = "DELETE";
  public static final String COPYRIGHT = "COPYRIGHT";

  public static final String USER = "USER";
  public static final String PAGE = "PAGE";
  public static final String TAB = "TAB";
  public static final String SECTION = "SECTION";
  public static final String MEDIA = "MEDIA";
  /** The header and footer (layout spec, Requirement 15.6); the rows have no id. */
  public static final String SITE_CHROME = "SITE_CHROME";
}
