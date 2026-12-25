package juloo.keyboard2.suggestions;

import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import juloo.cdict.Cdict;
import juloo.keyboard2.dict.Dictionaries;
import juloo.keyboard2.Config;
import juloo.keyboard2.ComposeKey;
import juloo.keyboard2.ComposeKeyData;

/** Keep track of the word being typed and provide suggestions for
    [CandidatesView]. */
public final class Suggestions
{
  Callback _callback;
  Config _config;
  boolean _enabled;
  /** Local word and bigram frequencies. Never leaves the device. */
  final PersonalDictionary _personal = new PersonalDictionary();
  /** Last completed word, used to predict the next one. */
  String _last_completed_word = null;
  /** Whether learned words can be recorded for the current editor. */
  boolean _learning_enabled = false;

  static final String PREF_PERSONAL_DICTIONARY = "personal_dictionary";

  /** Current suggestions. The best suggestion is at index [0]. */
  public String[] suggestions = new String[MAX_COUNT];
  /** Number of suggestions at the beginning of the [suggestions] array that
      are not [null]. */
  public int count = 0;
  public String emoji_suggestion = null;
  /** Number of suggestions in [suggestions]. */
  public static final int MAX_COUNT = 3;

  public Suggestions(Callback c, Config conf)
  {
    _callback = c;
    _config = conf;
    SharedPreferences prefs = Config.globalPrefs();
    if (prefs != null)
      _personal.load(prefs.getString(PREF_PERSONAL_DICTIONARY, ""));
  }

  public void started()
  {
    _enabled = _config.suggestions_enabled
      && _config.editor_config.should_show_candidates_view
      && !_config.split_layout;
    _learning_enabled =
      _enabled && !_config.editor_config.no_personalized_learning;
    _last_completed_word = null;
    clear();
  }

  public void currently_typed_word(String word)
  {
    if (!_enabled)
    {
      // Don't keep suggestions computed for a previous editor.
      if (count != 0 || emoji_suggestion != null)
      {
        clear();
        _callback.set_suggestions(this);
      }
      return;
    }
    if (_config.current_dictionary == null)
      clear();
    else if (word.length() == 0)
      query_next_words();
    else
      query_suggestions(word);
    _callback.set_suggestions(this);
  }

  /** Show the words that often follow the last completed word. */
  void query_next_words()
  {
    clear();
    if (_last_completed_word == null)
      return;
    String[] next = _personal.predict_next(_last_completed_word, MAX_COUNT);
    Set<String> seen = new HashSet<String>();
    int i = 0;
    for (String w : next)
      i = add_suggestion(seen, suggestions, w, i, MAX_COUNT);
    count = i;
  }

  void clear()
  {
    count = 0;
    for (int i = 0; i < MAX_COUNT; i++)
      suggestions[i] = null;
    emoji_suggestion = null;
  }

  int query_suggestions(String word)
  {
    Cdict dict = _config.current_dictionary;
    Cdict dict2 = _config.second_dictionary;
    if (dict2 == dict)
      dict2 = null;
    boolean first_char_upper = Character.isUpperCase(word.charAt(0));
    boolean all_caps = is_all_caps(word);
    word = apply_substitutions(word);
    Cdict.Result r = dict.find(word);
    Cdict.Result r2 = (dict2 == null) ? null : dict2.find(word);
    Set<String> seen = new HashSet<String>();
    int i = 0;
    if (r.found)
      i = add_suggestion(seen, suggestions, dict.word(r.index), i, MAX_COUNT);
    if (r2 != null && r2.found)
      i = add_suggestion(seen, suggestions, dict2.word(r2.index), i, MAX_COUNT);
    // Learned words first: they are the most relevant to this user.
    for (String learned : _personal.suggest(word, MAX_COUNT))
      i = add_suggestion(seen, suggestions, learned, i, MAX_COUNT);
    int[] suffixes = dict.suffixes(r, MAX_COUNT);
    int[] suffixes2 = (r2 == null) ? NO_RESULTS : dict2.suffixes(r2, MAX_COUNT);
    // Disable distance search for small words
    int[] dist = (word.length() < 3 || i + 1 >= MAX_COUNT) ? NO_RESULTS :
      dict.distance(word, 1, MAX_COUNT);
    int[] dist2 = (r2 == null || word.length() < 3 || i + 1 >= MAX_COUNT) ?
      NO_RESULTS : dict2.distance(word, 1, MAX_COUNT);
    // Alternate between both dictionaries so each language gets a slot.
    for (int j = 0; j < MAX_COUNT && i < MAX_COUNT; j++)
    {
      if (suffixes.length > j)
        i = add_suggestion(seen, suggestions, dict.word(suffixes[j]), i, MAX_COUNT);
      if (suffixes2.length > j && i < MAX_COUNT)
        i = add_suggestion(seen, suggestions, dict2.word(suffixes2[j]), i, MAX_COUNT);
      if (dist.length > j && i < MAX_COUNT)
        i = add_suggestion(seen, suggestions, dict.word(dist[j]), i, MAX_COUNT);
      if (dist2.length > j && i < MAX_COUNT)
        i = add_suggestion(seen, suggestions, dict2.word(dist2[j]), i, MAX_COUNT);
    }
    if (first_char_upper)
      capitalize_results(suggestions, i, all_caps);
    emoji_suggestion = query_emoji(word); // word with substitutions applied
    count = i;
    return i;
  }

  /** Add [word] to [out] unless it is already there. Return the new number of
      suggestions. Duplicates are compared without case. */
  public static int add_suggestion(Set<String> seen, String[] out, String word,
      int count, int max)
  {
    if (word == null || count >= max)
      return count;
    if (seen.add(word.toLowerCase(Locale.ROOT)))
      out[count++] = word;
    return count;
  }

  public static void capitalize_results(String[] s, int count,
      boolean all_caps)
  {
    for (int i = 0; i < count; i++)
    {
      String w = s[i];
      if (w == null || w.isEmpty())
        continue;
      if (all_caps)
        s[i] = w.toUpperCase(Locale.ROOT);
      else
        s[i] = w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1);
    }
  }

  /** Whether [w] contains at least one letter and no lowercase letter. */
  public static boolean is_all_caps(String w)
  {
    boolean has_letter = false;
    for (int i = 0; i < w.length();)
    {
      int c = w.codePointAt(i);
      i += Character.charCount(c);
      if (Character.isLetter(c))
      {
        has_letter = true;
        if (Character.isLowerCase(c) || Character.isTitleCase(c))
          return false;
      }
    }
    return has_letter;
  }

  String query_emoji(String word)
  {
    Cdict dict = _config.emoji_dictionary;
    // Disable emoji suggestion for short words
    if (dict == null || word.length() < 2)
      return null;
    Cdict.Result r = dict.find(word);
    if (r.found)
      return dict.word(r.index);
    int[] s = dict.suffixes(r, 1);
    if (s.length > 0)
      return dict.word(s[0]);
    return null;
  }

  /** Apply the same substitutions that were used when building the
      dictionaries to find word aliases. This catches missing diacritics for
      example. */
  String apply_substitutions(String w)
  {
    StringBuilder b = new StringBuilder(w);
    int len = w.length();
    for (int i = 0; i < len; i++)
    {
      char r =
        ComposeKey.transform_char(ComposeKeyData.substitutions, b.charAt(i));
      if (r != 0) b.setCharAt(i, r);
    }
    return b.toString();
  }

  /** Called when [word] is completed by a space or by a suggestion. Learn the
      word and the pair it makes with the previous word. */
  public void word_completed(String word)
  {
    if (!_learning_enabled || !PersonalDictionary.is_learnable(word))
      return;
    if (_last_completed_word != null)
      _personal.learn_pair(_last_completed_word, word);
    _personal.learn_word(word);
    _last_completed_word = word;
    save_personal_dictionary();
  }

  /** Remove [word] from the personal dictionary. */
  public void forget_word(String word)
  {
    _personal.forget_word(word);
    save_personal_dictionary();
  }

  /** The user undid [word], which was [original]. Lower its weight and learn
      the word the user really wanted. */
  public void word_undone(String word, String original)
  {
    if (word != null)
      _personal.penalize(word);
    if (PersonalDictionary.is_learnable(original))
    {
      _personal.learn_word(original);
      _last_completed_word = original;
    }
    save_personal_dictionary();
  }

  void save_personal_dictionary()
  {
    SharedPreferences prefs = Config.globalPrefs();
    if (prefs != null)
      prefs.edit()
        .putString(PREF_PERSONAL_DICTIONARY, _personal.to_string())
        .apply();
  }

  static final int[] NO_RESULTS = new int[0];

  public static interface Callback
  {
    public void set_suggestions(Suggestions suggestions);
  }
}
