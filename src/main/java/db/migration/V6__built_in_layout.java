package db.migration;

import com.ssasr.cms.page.BuiltInLayout;
import java.sql.PreparedStatement;
import java.util.Set;
import java.util.TreeSet;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Sets {@code page.built_in_layout} for the pages that keep their built-in layout (spec ssasr-single-image-and-layout,
 * Requirement 14.1), from the one list in {@link BuiltInLayout}. Only CONTENT pages; every other page keeps the default
 * FALSE from V5. A database seeded later gets the flag from the seed instead.
 */
public class V6__built_in_layout extends BaseJavaMigration {

  @Override
  public void migrate(Context context) throws Exception {
    Set<String> paths = new TreeSet<>(BuiltInLayout.PATHS);
    paths.addAll(BuiltInLayout.INTERLEAVED);
    try (PreparedStatement update = context.getConnection().prepareStatement(
        "UPDATE page SET built_in_layout = TRUE WHERE path = ? AND kind = 'CONTENT'")) {
      for (String path : paths) {
        update.setString(1, path);
        update.addBatch();
      }
      update.executeBatch();
    }
  }
}
