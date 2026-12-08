# 02 · Mindset

You said this project is very important. Here is how to think while you build it, so that at the end you
are not just someone who *has* a wallet backend, but someone who can *defend* one in an interview.

## 1. "If I can't explain it, it isn't done."
The rubric treats "unable to explain the submitted code" as a **critical failure**, the same level as a
security hole. So working code you don't understand scores worse than simpler code you fully own.
After each slice, explain it out loud (or to me) without looking at the code: what happens, in which
order, and why.

## 2. Think like a bank, not like a to-do app
In a to-do app a bug means a wrong checkbox. In a wallet a bug means money appears or disappears.
Ask these four questions about every feature:
1. **What if this runs twice?** (idempotency)
2. **What if two of these run at the same time?** (concurrency, locking)
3. **What if it crashes halfway?** (transactions, outbox, recovery)
4. **Can I prove afterwards what happened?** (ledger, audit log, correlation id)

## 3. The ledger is the truth
The balance on the wallet is a convenient number. The ledger (the list of immutable debit and credit
entries) is the *proof*. You never edit or delete a ledger entry; to undo something you add a new,
opposite entry (that's what a reversal is). If the balance and the ledger ever disagree, the
reconciliation job must find it.

## 4. Never lie about money
Never return "success" unless both ledger sides are committed. If you don't know the outcome (a
provider timed out), say `PENDING` or `UNKNOWN`. A slow honest answer beats a fast wrong one.

## 5. Small, finished slices beat big, half-finished layers
Finish one feature end to end (DB → API → test) before starting the next. You'll always have something
that runs, and each slice teaches you all the layers again, which is how they stick.

## 6. Make it fail on purpose
The assignment is full of failure drills: duplicate keys, concurrent debits, crash after debit, duplicate
Kafka event, provider timeout, Redis down. Seeing your system break *and then* fixing it is the deepest
learning in the whole project, and it is exactly what the demo asks you to show.

## 7. Tests are your evidence
A reviewer can't watch you code. Tests, query plans, load reports and logs are your evidence. Write the
test that *proves* the rule ("20 concurrent debits never make the balance negative"), not only tests
that the happy path works.

## 8. Use AI as a tutor, not a ghostwriter
- Ask *why*, not just *what*. Ask for the trade-offs of the other options.
- Type the code yourself where you're learning something new, even if I wrote it first.
- Verify claims: run it, read the official docs, check the query plan.
- Log it honestly in `ai-usage-log.md`; it's a graded deliverable.
- Never paste secrets, tokens or real personal data into any prompt.

## 9. Keep a "confusion list"
When something doesn't make sense, write it at the bottom of that day's summary note instead of
moving on and forgetting. Clear the list before the next phase starts.

## 10. Fast, but not exhausted
You want to move fast, and that's fine, but tired hours produce code you can't explain. Work in
focused blocks with breaks and sleep properly: concurrency, transactions and Kafka need time to settle
in your head. Stop each session at a point where you know what the next step is.

## 11. Commit like a professional
Small commits, clear messages (`feat(wallet): add balance endpoint with cache-aside`), no secrets,
no generated junk (`target/`, `.idea/`). Your git history is part of your portfolio.

## 12. Done means done
A task is done when: it works, it's tested, it's documented in a study note, it's in the checklist,
and you can explain it. Not before.
