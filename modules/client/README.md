# Client

The `client` module contains Kotlin implementation of [Hyperledger Iroha2](https://github.com/hyperledger/iroha/tree/iroha2-dev) library.

## Usage

```kotlin
val iroha2Client = Iroha2Client(PEER_URL, log = true)
```

## Paginated queries

Built-in list queries collect all batches for the requested range. Use
`pagination(limit, offset)` to select that range and `fetchSize(value)` to set
the batch size. The client sends each signed continuation to the peer that
started the query. Round-robin selection resumes with the next query.

When using `signAs`, keep the signed query private. It retains the signer for
continuations. To resume a cursor explicitly, configure the client with just
the peer that issued it. Custom extractors receive one response at a time.

## Examples

Check [tests](./src/test/kotlin/jp/co/soramitsu/iroha2) to find examples.