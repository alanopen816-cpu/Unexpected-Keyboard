package juloo.keyboard2.suggestions;

import org.junit.Test;
import static org.junit.Assert.*;

public class PersonalDictionaryTest
{
  @Test
  public void learn_and_suggest_prefix()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.learn_word("hola");
    d.learn_word("holanda");
    d.learn_word("adios");
    String[] s = d.suggest("hol", 3);
    assertEquals(2, s.length);
    assertEquals("hola", s[0]);
    assertEquals("holanda", s[1]);
  }

  @Test
  public void typed_word_is_not_suggested()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.learn_word("hola");
    assertEquals(0, d.suggest("hola", 3).length);
  }

  @Test
  public void most_frequent_word_first()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.learn_word("casa");
    d.learn_word("casas");
    d.learn_word("casas");
    String[] s = d.suggest("cas", 3);
    assertEquals("casas", s[0]);
    assertEquals("casa", s[1]);
  }

  @Test
  public void predict_next_word()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.learn_word("buenos");
    d.learn_word("dias");
    d.learn_pair("buenos", "dias");
    d.learn_word("noches");
    d.learn_pair("buenos", "noches");
    d.learn_pair("buenos", "noches");
    String[] s = d.predict_next("buenos", 2);
    assertEquals(2, s.length);
    assertEquals("noches", s[0]);
    assertEquals("dias", s[1]);
  }

  @Test
  public void penalize_removes_word()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.learn_word("casa");
    d.penalize("casa");
    assertFalse(d.is_learned("casa"));
  }

  @Test
  public void forget_word_removes_pairs()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.learn_word("buenos");
    d.learn_word("dias");
    d.learn_pair("buenos", "dias");
    d.forget_word("dias");
    assertEquals(0, d.predict_next("buenos", 3).length);
  }

  @Test
  public void reject_invalid_words()
  {
    assertFalse(PersonalDictionary.is_learnable("a"));
    assertFalse(PersonalDictionary.is_learnable("dos palabras"));
    assertFalse(PersonalDictionary.is_learnable("123"));
    assertTrue(PersonalDictionary.is_learnable("casa"));
    assertTrue(PersonalDictionary.is_learnable("don't"));
  }

  @Test
  public void save_and_load()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.learn_word("Hola");
    d.learn_word("mundo");
    d.learn_pair("hola", "mundo");
    String data = d.to_string();
    PersonalDictionary e = new PersonalDictionary();
    e.load(data);
    assertTrue(e.is_learned("hola"));
    assertEquals("Hola", e.suggest("hol", 1)[0]);
    assertEquals("mundo", e.predict_next("hola", 1)[0]);
  }

  @Test
  public void load_ignores_damaged_lines()
  {
    PersonalDictionary d = new PersonalDictionary();
    d.load("w\thola\tHola\t2\t5\nbroken line\nb\ta\tb\tx\t1\n");
    assertTrue(d.is_learned("hola"));
    assertEquals(0, d.predict_next("a", 3).length);
  }
}
