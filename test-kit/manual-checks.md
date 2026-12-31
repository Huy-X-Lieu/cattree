# Manual checks

The tests prove the API. This list proves the pages, and it takes about 35 minutes.
Copy it to `docs/manual-checks.md` on the first JavaScript Sunday. Each of your scripts names the rows that belong to it.
Run rows 1 to 30 on Day 9, all of them at Gate B, and again before every release.
Write the date beside a row when it passes. When a row fails, first decide who is wrong: the script, the API, or the contract.

Start with an empty database, so that the app loads fresh demo data, and use two windows: a normal one and a private one.

## A visitor

| | Do this | You must see |
| --- | --- | --- |
| 1 | Open `http://localhost:8080/` | twelve events with their posters, the soonest first, and six more on the second page |
| 2 | Choose **Music**, then **Online**, then type `lo-fi` | fewer events each time; the address of the page changes with every filter |
| 3 | Reload the page, then open the same address in the private window | the same filtered list |
| 4 | Open *Postmortem Club* | a time in New York, no address, and no Zoom link anywhere, not even in the network tab |
| 5 | Open *Storm Season*, on the second page | the time when sales open, and no button |
| 6 | Press **Log in to hold seats** on another event, and register a new account there | you come back to that event, logged in |

## A buyer

| | Do this | You must see |
| --- | --- | --- |
| 7 | Hold 2 seats for *Desert Strings* | a countdown from 5:00, and $50.00 + $5.00 = $55.00 |
| 8 | In the private window, open the same event | two seats fewer |
| 9 | Pay with the card that gets declined | an explanation, and the countdown goes on |
| 10 | Pay with the card that works | two tickets, each with a QR code |
| 11 | Hold a seat for another event, go back, and hold again | a message with a link to the order you already have |
| 12 | Release those seats | the order says so, and the seats are free again |
| 13 | Start the app with `CATTREE_HOLDSECONDS=20`, hold a seat, and wait | **Time’s up** at 0:00, and within 15 seconds **Your hold expired**, without a reload |
| 14 | Hold the only seat of *The One-Seat Dinner*, then open the event in the private window | **Sold out**, and no button |
| 15 | Get a free seat for *Study Room Chess* | no cards to choose from, and one ticket |
| 16 | Buy a ticket for *Lo-Fi Study Session, Live*, and press **Join the meeting** | the time when the meeting opens |

## An organizer (log in as dana)

| | Do this | You must see |
| --- | --- | --- |
| 17 | Add a venue with 25 places | it’s in the list |
| 18 | Plan an event there with 26 seats | the message stands beside the field **Seats** |
| 19 | Save it with 25 seats, and press **Publish** | a refusal: the poster is missing |
| 20 | Upload a text file that you renamed to `poster.png` | a refusal |
| 21 | Upload one of the demo posters, and publish | the event is on the home page of the private window |
| 22 | Open the event’s edit page | every time you typed, unchanged |
| 23 | Give an event the title `<img src=x onerror=alert(1)>`, publish it, and open the home page | that text as its title, and no alert |
| 24 | Cancel the event | it’s gone from the home page |
| 25 | Open **At the door**, and type a ticket code of one of dana’s events, twice | green the first time, red the second |

## Somebody who lies

Open the browser’s developer tools, and use its console. Every answer must be a 4xx, and nothing in the database may change.
Begin with this line. It brings your own function into the console: `const { callApi } = await import('/ui_common.js');`

| | Type this as alice | You must see |
| --- | --- | --- |
| 26 | `await callApi('/api/events/4/hold', { method: 'POST', body: { quantity: 99 } })` | 400 |
| 27 | `await callApi('/api/sales/1')`, where 1 is somebody else’s order | 404 |
| 28 | `await callApi('/api/organizer/events/4/cancel', { method: 'POST', body: { reason: 'mine now' } })` | 404 |
| 29 | `await callApi('/api/admin/events')` | 403 |
| 30 | Log in at `/login.html?next=//example.com` | CatTree’s own home page, not `example.com` |

## From Phase B on

| | Do this | You must see |
| --- | --- | --- |
| 31 | Open one event’s edit page in two windows, and save both | the second window is told that somebody was faster |
| 32 | Lower the seats of an event below the number already taken | a refusal that names the number |
| 33 | Restart the app while you’re logged in, and reload the page | you’re still logged in |
| 34 | In the network tab, choose **Offline**, press **Pay**, go online, and press it again | one payment in the database |

## Your own scripts

| | Do this | You must see |
| --- | --- | --- |
| 35 | In the network tab, choose **3G**, and click five categories as fast as you can | the events of the last one |
| 36 | Open `/event.html?id=../me` with the network tab open | one request to `/api/me`, for the bar, and not two; a sentence, and a way back |
| 37 | Hold a seat, open another tab for three minutes, and come back | the same time left as on your phone’s stopwatch |
| 38 | Set your computer’s clock ten minutes ahead, and reload the checkout | the same time left as before |
| 39 | Log in at `/login.html?next=/%09/example.com` | CatTree’s own home page, not `example.com` |
| 40 | Open *Build It by Breakfast*, and then *Desert Strings* | the hackathon ends on the next day, with a date; the concert’s end is only a time |

## On your phone

Rows 1, 7, 10 and 25 again, on a real phone. Before Ship it, use your computer’s address in the same Wi-Fi, such as `http://192.168.1.20:8080`.
