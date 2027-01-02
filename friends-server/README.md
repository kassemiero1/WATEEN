# Wateen Friends server

The small server that passes friends' numbers from one phone to the other. Everything it holds is
locked on the phones: it never sees names, numbers or codes, and it can't open what it stores. It is
one file, `worker.js`, on Cloudflare's free plan (100,000 requests a day; one person uses about 100).

## Setting it up (once, about 10 minutes, free)

1. Make a free account at https://dash.cloudflare.com/sign-up. No card is needed.
2. In the menu choose **Storage & databases**, then **D1 SQL database**, then **Create**.
   Name it `wateen-friends` and create it. Nothing else to do there; the tables make themselves.
3. In the menu choose **Workers & Pages** (under **Compute**), **Create**, then **Start with Hello World**.
   Name it `wateen-friends` and press **Deploy**.
4. On the worker's page open **Bindings**, **Add binding**, **D1 database**. Variable name: `DB`
   (capitals). Database: `wateen-friends`. Save.
5. Press **Edit code**, delete what is there, paste all of `worker.js`, and press **Deploy**.
6. Open the worker's address (it ends in `.workers.dev`). It should say **Wateen Friends is running.**
   If it says **Almost ready**, step 4 is missing.
7. Put that address in `FriendsServer.address` on iPhone (`Wateen/Services/FriendsStore.swift`) and
   Android (`friends/FriendsStore.kt`), without a slash at the end.

Cloudflare changes its menus now and then; the names above are from January 2027.

## What it keeps, and for how long

| What | How long |
| --- | --- |
| An invitation, locked with the 8-character code | 24 hours, or until it is used |
| A request to connect, locked with the same code | 30 days, or until it is answered |
| Who is friends with whom, as random-looking ids | until one of them removes the other |
| The newest locked box from each friend to each friend | 90 days after it was last renewed |
| How often an address tried, as a hash | 1 hour |

**Settings on the phone → Friends → Turn off Friends** deletes everything of that person's at once.

## Tests

```
cd friends-server && npm install && npm test   # the real worker on a local database
test/phones.sh                                 # Android's own code against it
test/iphone.sh                                 # the iPhone's, on a Mac (GitHub runs it in every Build)
```
