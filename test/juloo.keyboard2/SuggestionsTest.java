package juloo.keyboard2;

import java.util.HashSet;
import java.util.Set;
import juloo.keyboard2.suggestions.Suggestions;
import org.junit.Test;
import static org.junit.Assert.*;

public class SuggestionsTest
{
  @Test
  public void capitalize_first_letter()
  {
    String[] s = {"hola", "hoya"};
    Suggestions.capitalize_results(s, 2, false);
    assertEquals("Hola", s[0]);
    assertEquals("Hoya", s[1]);
  }

  @Test
  public void capitalize_all_caps()
  {
    String[] s = {"hola", "hoya"};
    Suggestions.capitalize_results(s, 2, true);
    assertEquals("HOLA", s[0]);
    assertEquals("HOYA", s[1]);
  }

  @Test
  public void detect_all_caps()
  {
    assertTrue(Suggestions.is_all_caps("HOLA"));
    assertTrue(Suggestions.is_all_caps("HOLA2"));
    assertFalse(Suggestions.is_all_caps("Hola"));
    assertFalse(Suggestions.is_all_caps("hola"));
    assertFalse(Suggestions.is_all_caps("123"));
    assertFalse(Suggestions.is_all_caps(""));
  }

  @Test
  public void deduplicate_suggestions()
  {
    String[] s = new String[Suggestions.MAX_COUNT];
    Set<String> seen = new HashSet<String>();
    int count = 0;
    count = Suggestions.add_suggestion(seen, s, "casa", count, Suggestions.MAX_COUNT);
    count = Suggestions.add_suggestion(seen, s, "Casa", count, Suggestions.MAX_COUNT);
    count = Suggestions.add_suggestion(seen, s, "casas", count, Suggestions.MAX_COUNT);
    assertEquals(2, count);
    assertEquals("casa", s[0]);
    assertEquals("casas", s[1]);
  }

  @Test
  public void stop_at_max_count()
  {
    String[] s = new String[Suggestions.MAX_COUNT];
    Set<String> seen = new HashSet<String>();
    int count = 0;
    for (int i = 0; i < 10; i++)
      count = Suggestions.add_suggestion(seen, s, "w" + i, count, Suggestions.MAX_COUNT);
    assertEquals(Suggestions.MAX_COUNT, count);
  }
}
