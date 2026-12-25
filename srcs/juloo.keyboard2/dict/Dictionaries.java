package juloo.keyboard2.dict;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import juloo.cdict.Cdict;
import juloo.keyboard2.Config;
import juloo.keyboard2.DirectBootAwarePreferences;
import juloo.keyboard2.Logs;
import juloo.keyboard2.Utils;

/** Manage and load installed dictionaries. */
public final class Dictionaries
{
  public static Dictionaries instance(Context ctx)
  {
    if (_instance == null)
    {
      // Device protected storage so the installed dictionaries are known during
      // direct boot, when credential protected storage is locked.
      SharedPreferences prefs =
        DirectBootAwarePreferences.get_protected_prefs(ctx, "dictionaries");
      _instance = new Dictionaries(ctx, prefs);
    }
    return _instance;
  }

  /** Load the given dictionary and set it as the current dictionary in
      [config]. If [name] is null, unset the current dictionary. */
  public void set_current_dictionary(Config config, String name)
  {
    config.current_dictionary_name = null;
    config.current_dictionary = null;
    config.emoji_dictionary = null;
    if (name == null)
      return;
    Cdict[] dicts = load(name);
    if (dicts == null)
      return;
    config.current_dictionary_name = name;
    config.current_dictionary = find_by_name(dicts, "main");
    config.emoji_dictionary = find_by_name(dicts, "emoji");
  }

  /** Load the dictionary used in addition to the current one and set it in
      [config]. If [name] is null, unset it. */
  public void set_second_dictionary(Config config, String name)
  {
    config.second_dictionary = null;
    if (name == null)
      return;
    Cdict[] dicts = load(name);
    if (dicts != null)
      config.second_dictionary = find_by_name(dicts, "main");
  }

  /** Util for finding a dictionary by name. Returns [null] if not found. */
  public static Cdict find_by_name(Cdict[] dicts, String name)
  {
    for (Cdict d : dicts)
      if (d.name.equals(name))
        return d;
    return null;
  }

  /** Load an installed dictionary. Return [null] if the requested dictionary
      is not installed or the dictionary couldn't be loaded. */
  public synchronized Cdict[] load(String dict_name)
  {
    Cdict[] dict = _loaded_dictionaries.get(dict_name);
    if (dict != null)
      return dict;
    dict = load_uncached(dict_name);
    // Don't cache failures so that a failed dictionary can be loaded again.
    if (dict != null)
      _loaded_dictionaries.put(dict_name, dict);
    return dict;
  }

  /** Whether [dict_name] is already loaded and ready to use. */
  public synchronized boolean is_loaded(String dict_name)
  {
    return _loaded_dictionaries.get(dict_name) != null;
  }

  /** Load a dictionary on a background thread then run [on_loaded] on the main
      thread. [on_loaded] runs even if the load failed. */
  public void load_async(final String dict_name, final Runnable on_loaded)
  {
    _executor.execute(new Runnable()
        {
          public void run()
          {
            load(dict_name);
            _handler.post(on_loaded);
          }
        });
  }

  public Set<String> get_installed() { return _installed_dictionaries; }

  /** The selected dictionary for the current layout. */
  public String get_selected(Config config)
  {
    return _shared_prefs.getString(dict_selection_pref_name(config), null);
  }

  /** Set the dictionary returned by [get_selected()] for the current layout. */
  public void set_selected(Config config, String dict_name)
  {
    _shared_prefs.edit()
      .putString(dict_selection_pref_name(config), dict_name)
      .apply();
  }

  public void install(String dict_name, byte[] data) throws IOException
  {
    FileOutputStream outp = _context.openFileOutput(dict_file_name(dict_name),
        Context.MODE_PRIVATE);
    outp.write(data);
    outp.close();
    set_installed(dict_name);
  }

  /** Return the absolute path used to store the dictionary with the given
      name. Return the same result whether the dictionary is installed or not. */
  public File get_install_location(String dict_name)
  {
    return _context.getFileStreamPath(dict_file_name(dict_name));
  }

  /** Declare a dictionary as installed. A dictionary file must exist at the
      path returned by [get_install_location(dict_name)]. */
  public synchronized void set_installed(String dict_name)
  {
    _installed_dictionaries.add(dict_name);
    _loaded_dictionaries.remove(dict_name);
    save();
  }

  public synchronized void uninstall(String dict_name)
  {
    _context.deleteFile(dict_file_name(dict_name));
    _installed_dictionaries.remove(dict_name);
    _loaded_dictionaries.remove(dict_name);
    save();
  }

  /** Private */

  Context _context;
  Set<String> _installed_dictionaries;
  SharedPreferences _shared_prefs;
  /** Least recently used dictionaries. Loading a dictionary is expensive so
      keep a few of them in memory. */
  Map<String, Cdict[]> _loaded_dictionaries;
  /** There can be only one load at a time. */
  final ExecutorService _executor = Executors.newSingleThreadExecutor();
  final Handler _handler = new Handler(Looper.getMainLooper());

  static Dictionaries _instance = null;

  static final String PREF_INSTALLED_DICTS = "installed";
  static final int MAX_CACHED_DICTIONARIES = 3;

  Dictionaries(Context ctx, SharedPreferences prefs)
  {
    _context = ctx;
    _installed_dictionaries = new HashSet();
    _shared_prefs = prefs;
    _loaded_dictionaries =
      new LinkedHashMap<String, Cdict[]>(4, 0.75f, true)
      {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Cdict[]> e)
        {
          return size() > MAX_CACHED_DICTIONARIES;
        }
      };
    Set<String> installed = prefs.getStringSet(PREF_INSTALLED_DICTS, null);
    if (installed != null)
      _installed_dictionaries.addAll(installed);
  }

  Cdict[] load_uncached(String dict_name)
  {
    if (!_installed_dictionaries.contains(dict_name))
      return null;
    try
    {
      FileInputStream inp = _context.openFileInput(dict_file_name(dict_name));
      byte[] data = Utils.read_all_bytes(inp);
      inp.close();
      return Cdict.of_bytes(data);
    }
    catch (IOException e) { return null; }
    catch (Cdict.ConstructionError e) { return null; }
  }

  void save()
  {
    _shared_prefs.edit()
      .putStringSet(PREF_INSTALLED_DICTS, _installed_dictionaries)
      .commit();
  }

  static String dict_file_name(String dict_name)
  {
    return dict_name + ".dict";
  }

  static String dict_selection_pref_name(Config config)
  {
    String lang_tag = (config.device_locales.default_ != null) ?
      config.device_locales.default_.lang_tag : "";
    return "selection:" + lang_tag + "-" + config.get_current_layout();
  }
}
