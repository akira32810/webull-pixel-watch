# Webull Pixel Watch

This project was built with the help of AI.

Wear OS app for Pixel Watch that shows Webull equity positions, balance, and profit or loss. Tap a position to open a detail view and send a market close. The rotating crown scrolls the list.

The app calls:

- `GET https://strivetechies.com/webull/positions`
- `POST https://strivetechies.com/webull/close`

Those routes are served by `webull_api.py` in [twilio-watch-backend](https://github.com/akira32810/twilio-watch-backend), which uses the trading code in [webull-learning-experiences](https://github.com/akira32810/webull-learning-experiences).

## Setup

Open in Android Studio, build for Wear OS, and sign with your own keystore. Change `POSITIONS_URL` and `CLOSE_URL` in `MainActivity` if you host the API yourself.

No broker keys or tokens are included.
