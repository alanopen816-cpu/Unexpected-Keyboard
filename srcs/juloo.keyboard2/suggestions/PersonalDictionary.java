package juloo.keyboard2.suggestions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Frequencies of the words the user types and of the pairs of words that
    follow each other. Everything stays on the device. */
public final class PersonalDictionary
{
  /** Maximum number of words and pairs kept in memory. */
  static final int MAX_WORDS = 500;
  static final int MAX_PAIRS = 500;
  static final int MAX_WORD_LEN = 40;

  static final class Word
  {
    /** The word as it was typed last time. */
    String form;
    int count;
    long last;
  }

  static final class Pair
  {
    int count;
    long last;
  }

  final Map<String, Word> _words = new HashMap<String, Word>();
  /** Keys are "previous\tnext", both normalized. */
  final Map<String, Pair> _pairs = new HashMap<String, Pair>();
  long _clock = 0;

  public static String normalize(String w)
  {
    return w.toLowerCase(Locale.ROOT);
  }

  /** Whether [w] is a word that can be learned: only letters, digits, quotes
      and dashes, at least 2 characters long. */
  public static boolean is_learnable(String w)
  {
    if (w == null)
      return false;
    int n = w.length();
    if (n < 2 || n > MAX_WORD_LEN)
      return false;
    boolean has_letter = false;
    for (int i = 0; i < n;)
    {
      int c = w.codePointAt(i);
      i += Character.charCount(c);
      if (Character.isLetter(c))
        has_letter = true;
      else if (!Character.isDigit(c) && c != '\'' && c != '-')
        return false;
    }
    return has_letter;
  }

  public void learn_word(String word)
  {
    if (!is_learnable(word))
      return;
    String key = normalize(word);
    Word e = _words.get(key);
    if (e == null)
    {
      e = new Word();
      _words.put(key, e);
    }
    e.form = word;
    e.count++;
    e.last = ++_clock;
    prune();
  }

  /** Decrease the weight of [word]. Remove it when it has no weight left. */
  public void penalize(String word)
  {
    String key = normalize(word);
    Word e = _words.get(key);
    if (e == null)
      return;
    e.count--;
    e.last = ++_clock;
    if (e.count <= 0)
      _words.remove(key);
  }

  /** Remove [word] and every pair of words that contains it. */
  public void forget_word(String word)
  {
    String key = normalize(word);
    _words.remove(key);
    List<String> to_remove = new ArrayList<String>();
    for (String pair_key : _pairs.keySet())
    {
      String[] p = pair_key.split("\t", 2);
      if (p.length == 2 && (p[0].equals(key) || p[1].equals(key)))
        to_remove.add(pair_key);
    }
    for (String pair_key : to_remove)
      _pairs.remove(pair_key);
  }

  public boolean is_learned(String word)
  {
    return _words.containsKey(normalize(word));
  }

  public int count(String word)
  {
    Word e = _words.get(normalize(word));
    return (e == null) ? 0 : e.count;
  }

  /** Words that start with [prefix], best first. The typed word is not
      included in the results. */
  public String[] suggest(String prefix, int max)
  {
    String p = normalize(prefix);
    List<Word> found = new ArrayList<Word>();
    for (Map.Entry<String, Word> e : _words.entrySet())
      if (!e.getKey().equals(p) && e.getKey().startsWith(p))
        found.add(e.getValue());
    return forms_of(found, max);
  }

  /** Words that were written after [previous], best first. */
  public String[] predict_next(String previous, int max)
  {
    String p = normalize(previous) + "\t";
    List<Word> found = new ArrayList<Word>();
    for (Map.Entry<String, Pair> e : _pairs.entrySet())
    {
      if (!e.getKey().startsWith(p))
        continue;
      String next = e.getKey().substring(p.length());
      Word w = _words.get(next);
      if (w == null)
      {
        w = new Word();
        w.form = next;
      }
      // Use the pair frequency to rank the words.
      Word ranked = new Word();
      ranked.form = w.form;
      ranked.count = e.getValue().count;
      ranked.last = e.getValue().last;
      found.add(ranked);
    }
    return forms_of(found, max);
  }

  void learn_pair(String previous, String next)
  {
    if (!is_learnable(previous) || !is_learnable(next))
      return;
    String a = normalize(previous);
    String b = normalize(next);
    if (a.equals(b))
      return;
    String key = a + "\t" + b;
    Pair e = _pairs.get(key);
    if (e == null)
    {
      e = new Pair();
      _pairs.put(key, e);
    }
    e.count++;
    e.last = ++_clock;
    prune();
  }

  String[] forms_of(List<Word> found, int max)
  {
    found.sort(new Comparator<Word>()
        {
          public int compare(Word a, Word b)
          {
            if (a.count != b.count)
              return b.count - a.count;
            // On equal counts, prefer the shortest word then the newest one.
            if (a.form.length() != b.form.length())
              return a.form.length() - b.form.length();
            return Long.compare(b.last, a.last);
          }
        });
    int n = Math.min(max, found.size());
    String[] out = new String[n];
    for (int i = 0; i < n; i++)
      out[i] = found.get(i).form;
    return out;
  }

  void prune()
  {
    while (_words.size() > MAX_WORDS)
      remove_worst_word();
    while (_pairs.size() > MAX_PAIRS)
      remove_worst_pair();
  }

  void remove_worst_word()
  {
    String worst = null;
    Word worst_e = null;
    for (Map.Entry<String, Word> e : _words.entrySet())
      if (worst_e == null || is_worse(e.getValue().count, e.getValue().last,
            worst_e.count, worst_e.last))
      {
        worst = e.getKey();
        worst_e = e.getValue();
      }
    if (worst != null)
      _words.remove(worst);
  }

  void remove_worst_pair()
  {
    String worst = null;
    Pair worst_e = null;
    for (Map.Entry<String, Pair> e : _pairs.entrySet())
      if (worst_e == null || is_worse(e.getValue().count, e.getValue().last,
            worst_e.count, worst_e.last))
      {
        worst = e.getKey();
        worst_e = e.getValue();
      }
    if (worst != null)
      _pairs.remove(worst);
  }

  static boolean is_worse(int count, long last, int other_count, long other_last)
  {
    if (count != other_count)
      return count < other_count;
    return last < other_last;
  }

  /** Save the dictionary as text. Each line is either
      "w key form count last" or "b previous next count last", tab separated. */
  public String to_string()
  {
    StringBuilder b = new StringBuilder();
    for (Map.Entry<String, Word> e : _words.entrySet())
    {
      Word w = e.getValue();
      b.append("w\t").append(e.getKey()).append('\t').append(w.form)
        .append('\t').append(w.count).append('\t').append(w.last).append('\n');
    }
    for (Map.Entry<String, Pair> e : _pairs.entrySet())
    {
      Pair p = e.getValue();
      b.append("b\t").append(e.getKey()).append('\t')
        .append(p.count).append('\t').append(p.last).append('\n');
    }
    return b.toString();
  }

  public void load(String data)
  {
    _words.clear();
    _pairs.clear();
    _clock = 0;
    if (data == null)
      return;
    for (String line : data.split("\n"))
    {
      String[] p = line.split("\t");
      try
      {
        if (p.length == 5 && p[0].equals("w"))
        {
          Word w = new Word();
          w.form = p[2];
          w.count = Integer.parseInt(p[3]);
          w.last = Long.parseLong(p[4]);
          if (w.count > 0 && is_learnable(p[1]))
            _words.put(p[1], w);
          _clock = Math.max(_clock, w.last);
        }
        else if (p.length == 5 && p[0].equals("b"))
        {
          Pair pair = new Pair();
          pair.count = Integer.parseInt(p[3]);
          pair.last = Long.parseLong(p[4]);
          if (pair.count > 0)
            _pairs.put(p[1] + "\t" + p[2], pair);
          _clock = Math.max(_clock, pair.last);
        }
      }
      catch (NumberFormatException e)
      {
        // Ignore damaged lines.
      }
    }
    prune();
  }
}
