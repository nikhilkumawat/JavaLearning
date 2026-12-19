# Java Code Review — Runtime Behavior Gotchas

![Java Code Review Gotchas](./java-code-review-infographic.svg)

**Package:** `com.example.javacodereview`  
**Code:** `JavaRuntimeGotchas.java`  
**Tests:** `src/test/java/com/example/javacodereview/JavaRuntimeGotchasTest.java`

## Problem
Review a Java snippet quickly and state its **exact runtime behavior** and **why**.

## Six classic snippets and exact behavior
| Snippet | Exact Result | Why | Fix |
|---|---|---|---|
| `Integer a = 127, b = 127; a == b` vs `128` | `true` for `127`, `false` for `128` | `Integer` caches boxed values only in `[-128, 127]`. | Use `.equals()`. |
| `try { return "A"; } finally { return "B"; }` | Returns `"B"` | `finally` return overrides `try` return and hides exceptions. | Do not `return` in `finally`. |
| `"hello" == new String("hello")` | `false` | Literal uses the string pool; `new` creates a new heap object. | Use `.equals()`. |
| Mutate `HashMap` key field used in `hashCode()` | `map.get(key)` returns `null` | Entry stays in the old hash bucket. | Use immutable keys (`final` fields). |
| `Arrays.asList("a", "b").add("c")` | Throws `UnsupportedOperationException` | Returns a fixed-size list backed by an array. | Wrap in `new ArrayList<>(...)`. |
| `list.remove(x)` inside for-each loop | Throws `ConcurrentModificationException` *(except removing the second-to-last element, where `hasNext()` stops early!)* | Fail-fast iterator checks `modCount` on `next()`. | Use `Iterator.remove()` or `removeIf()`. |

## Code-review checklist
Check: `==` vs `.equals()`, null safety, mutable keys, `finally` blocks, collection mutability, integer overflow, and thread safety.
