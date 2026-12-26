package consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import jp.co.soramitsu.iroha.java.FieldValidator;
import jp.co.soramitsu.iroha.java.Transaction;
import jp.co.soramitsu.iroha.java.TransactionBuilder;
import jp.co.soramitsu.iroha.java.ValidationException;
import org.junit.Test;

public class DescriptionLimitTest {

  @Test
  public void enforcesCustomLimitOnNewAndReopenedTransactions() {
    FieldValidator.Config limit = new FieldValidator.Config(3);
    TransactionBuilder builder = Transaction.builder("alice@test", limit);
    builder.transferAsset("alice@test", "bob@test", "usd#test", "abc", "1");
    assertDescriptionRejected(builder, "abcd");

    TransactionBuilder reopened = builder.build().makeMutable(new FieldValidator.Config(1));
    reopened.transferAsset("alice@test", "bob@test", "usd#test", "a", "1");
    assertDescriptionRejected(reopened, "ab");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeLimits() {
    new FieldValidator.Config(-1);
  }

  private static void assertDescriptionRejected(TransactionBuilder builder, String description) {
    try {
      builder.transferAsset("alice@test", "bob@test", "usd#test", description, "1");
      fail("Expected the description limit to be enforced");
    } catch (ValidationException error) {
      assertEquals(ValidationException.Type.DESCRIPTION, error.getType());
    }
  }
}
