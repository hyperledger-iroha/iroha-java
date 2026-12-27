package consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

import java.util.Collections;
import jp.co.soramitsu.iroha.java.BlocksQuery;
import jp.co.soramitsu.iroha.java.FieldValidator;
import jp.co.soramitsu.iroha.java.Query;
import jp.co.soramitsu.iroha.java.Transaction;
import jp.co.soramitsu.iroha.java.TransactionBuilder;
import jp.co.soramitsu.iroha.java.Utils;
import jp.co.soramitsu.iroha.java.ValidationException;
import org.junit.Test;

public class DescriptionLimitTest {

  @Test
  public void defaultLimitAppliesToNewAndReopenedTransactions() {
    String allowed = String.join("", Collections.nCopies(64, "x"));
    new FieldValidator().checkDescription(allowed);
    TransactionBuilder builder = Transaction.builder("alice@test");
    builder.transferAsset("alice@test", "bob@test", "usd#test", allowed, "1");
    assertDescriptionRejected(builder, allowed + "x");

    TransactionBuilder reopened = builder.build().makeMutable();
    reopened.transferAsset("alice@test", "bob@test", "usd#test", allowed, "1");
    assertDescriptionRejected(reopened, allowed + "x");
  }

  @Test
  public void extendedLimitIsLocalToTheConfiguredBuilder() {
    String description = String.join("", Collections.nCopies(65, "x"));
    TransactionBuilder configured = Transaction.builder("alice@test", new FieldValidator.Config(65));
    configured.transferAsset("alice@test", "bob@test", "usd#test", description, "1");
    assertDescriptionRejected(configured, description + "x");
    assertDescriptionRejected(Transaction.builder("alice@test"), description);
  }

  @Test
  public void queryAndBatchFactoriesDoNotRequireDescriptionSettings() {
    assertNotNull(Query.builder("alice@test", 1L));
    assertNotNull(BlocksQuery.builder("alice@test", 1L));
    assertFalse(Utils.createTxUnsignedOrderedBatch(Collections.emptyList()).iterator().hasNext());
    assertFalse(Utils.createTxUnsignedAtomicBatch(Collections.emptyList()).iterator().hasNext());
  }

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
