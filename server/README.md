# 4Car Garage — Self-Hosted Server & Web App

Run the full 4Car Garage dashboard on your own server and keep it in two-way sync with your Android phone.

## Quick Start (Docker Compose)

1. Pull the repo on your server:
   ```bash
   git clone https://github.com/Bobvark/Cars.git
   cd Cars/server
   ```
2. Create your `.env` file (kept out of Git):
   ```bash
   cp .env.example .env
   # Edit .env and set a strong SYNC_TOKEN
   ```
3. Start the server:
   ```bash
   docker compose up -d --build
   ```
4. Open `http://<your-server-ip>:8080` in any browser.
5. On your phone in **4Car Garage -> Settings -> 4Car Garage Server Sync**:
   - Enter your server URL (e.g. `http://<your-server-ip>:8080` or your Tailscale/reverse-proxy HTTPS URL)
   - Enter the same `SYNC_TOKEN`
   - Tap **Save**, **Test Connection**, and **Sync Now**.

## Quick Start (Python directly)

```bash
cd server
pip install -r requirements.txt
export SYNC_TOKEN="your-secret-token"
export DB_PATH="./data/garage.db"
uvicorn app:app --host 0.0.0.0 --port 8080
```

## Updating Later
```bash
git pull
docker compose up -d --build
```
