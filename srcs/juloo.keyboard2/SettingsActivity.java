package juloo.keyboard2;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.preference.ListPreference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceManager;
import java.util.ArrayList;
import java.util.List;
import juloo.keyboard2.dict.Dictionaries;
import juloo.keyboard2.dict.SupportedDictionaries;

public class SettingsActivity extends PreferenceActivity
{
  @Override
  public void onCreate(Bundle savedInstanceState)
  {
    super.onCreate(savedInstanceState);
    // The preferences can't be read when in direct-boot mode. Avoid crashing
    // and don't allow changing the settings.
    // Run the config migration on this prefs as it might be different from the
    // one used by the keyboard, which have been migrated.
    try
    {
      Config.migrate(getPreferenceManager().getSharedPreferences());
    }
    catch (Exception _e) { fallbackEncrypted(); return; }
    addPreferencesFromResource(R.xml.settings);

    boolean foldableDevice = FoldStateTracker.isFoldableDevice(this);
    findPreference("margin_bottom_portrait_unfolded").setEnabled(foldableDevice);
    findPreference("margin_bottom_landscape_unfolded").setEnabled(foldableDevice);
    findPreference("horizontal_margin_portrait_unfolded").setEnabled(foldableDevice);
    findPreference("horizontal_margin_landscape_unfolded").setEnabled(foldableDevice);
    findPreference("keyboard_height_unfolded").setEnabled(foldableDevice);
    findPreference("keyboard_height_landscape_unfolded").setEnabled(foldableDevice);
    setup_second_dictionary();
  }

  /** Fill the second dictionary list with the installed dictionaries. */
  void setup_second_dictionary()
  {
    ListPreference second =
      (ListPreference)findPreference("second_dictionary");
    if (second == null)
      return;
    Dictionaries dicts = Dictionaries.instance(this);
    SupportedDictionaries sd = SupportedDictionaries.get(getResources());
    List<String> names = new ArrayList<String>(dicts.get_installed());
    CharSequence[] entries = new CharSequence[names.size() + 1];
    CharSequence[] values = new CharSequence[names.size() + 1];
    entries[0] = getString(R.string.pref_second_dictionary_none);
    values[0] = "";
    for (int i = 0; i < names.size(); i++)
    {
      entries[i + 1] = sd.get_display_name(names.get(i));
      values[i + 1] = names.get(i);
    }
    second.setEntries(entries);
    second.setEntryValues(values);
    if (second.getValue() == null)
      second.setValue("");
  }

  void fallbackEncrypted()
  {
    // Can't communicate with the user here.
    finish();
  }

  protected void onStop()
  {
    DirectBootAwarePreferences
      .copy_preferences_to_protected_storage(this,
          getPreferenceManager().getSharedPreferences());
    super.onStop();
  }
}
