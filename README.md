# ✈️ TripSplit: Smart Trip Expense Splitter

A web app that makes splitting group trip expenses simple. Add expenses, see who owes whom, get budget alerts and predictions, import UPI payments, and ask a chatbot about your trip. Built with **Java and Spring Boot**, with a clean, interactive interface that works on phone and desktop.

## ✨ Features

| Feature | What it does |
|---|---|
| **Trips and invites** | Create a trip and invite friends with a 6-letter code or a shareable invite link |
| **Expense tracking** | Add expenses with the payer and the people sharing them, split equally |
| **Auto categories** | Detects Food, Travel, Stay, Shopping or Other from the expense title |
| **Smart settle-up** | Calculates balances and the minimum number of payments needed to settle everyone |
| **Settle-up history** | A record of who paid whom and when |
| **Trip budget limit** | Progress bar plus notifications at 50%, 80% and 100% of the budget |
| **Budget prediction** | Estimates the total trip cost from the average spending of past trips |
| **Smart reminders** | Polite, funny or formal reminder messages for people who still owe money |
| **Chatbot assistant** | Ask "Who owes whom?", "How much did we spend on food?" or "Budget left?" |
| **Offline entry** | Add expenses without internet. They are saved on the device and sync automatically, with no duplicates |
| **UPI statement import** | Upload a CSV, pick a date window, and likely group payments are highlighted |
| **Notifications** | In-app alerts for new expenses, joins, budget limits and settlements |

## 🛠️ Tech Stack

- **Backend:** Java 17+, Spring Boot 3, Spring JDBC, REST APIs
- **Database:** H2 (file based, no setup needed)
- **Frontend:** HTML, CSS and vanilla JavaScript (single page, no frameworks)
- **Build tool:** Maven

## 🚀 How to Run

**Requirements:** JDK 17 or newer, and Maven (or run it directly from VS Code with the Java extension).

```bash
git clone https://github.com/rinisahu21/tripsplit.git
cd tripsplit
mvn spring-boot:run
```

Then open **http://localhost:8080** in your browser.

**Run from VS Code:** open the folder, then open `src/main/java/com/tripsplit/App.java` and click **Run** above the `main` method.

The database is created automatically in a `data/` folder.

## 🧪 Try It Out

1. Enter your name and create a trip (set a budget, e.g. 10000).
2. Add a few expenses such as "Swiggy dinner" or "Uber cab" and watch the categories get detected.
3. Open a second browser window, log in with another name, and join using the trip code.
4. Check the **Settle**, **Insights** and **Chat** tabs.
5. In the **UPI** tab, upload `sample-upi.csv` and choose the dates 2026-11-20 to 2026-11-23.
6. To test offline mode, open the browser dev tools (F12), set the Network tab to **Offline**, add an expense, then go back **Online**.

## 📸 Screenshots

_Add your screenshots here, for example:_

```
![Home](screenshots/home.png)
![Expenses](screenshots/expenses.png)
![Insights](screenshots/insights.png)
```

## 🧠 How It Works

- **Debt simplification:** Every expense updates a balance for each member. The largest debtor is matched with the largest creditor repeatedly, which keeps the number of payments small.
- **Auto categorization:** Keyword rules match merchant and expense names (for example "swiggy" becomes Food and "uber" becomes Travel).
- **Budget prediction:** Uses the average cost per person per day from past trips, multiplied by the group size and number of days. With no past trips it uses ₹1,500 per person per day.
- **Offline sync:** Each expense gets a unique ID on the device. Entries made offline wait in local storage and are sent when the connection returns. The server ignores IDs it has already seen, so nothing is duplicated.
- **Chatbot:** Understands common questions by intent and answers from the trip's real data, with no external API key needed.

## 📁 Project Structure

```
tripsplit/
├── pom.xml
├── sample-upi.csv
└── src/main/
    ├── java/com/tripsplit/
    │   ├── App.java        # Spring Boot entry point
    │   └── Api.java        # REST endpoints and logic
    └── resources/
        ├── application.properties
        ├── schema.sql      # Database tables
        └── static/index.html   # The whole user interface
```

## 🔌 Main API Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/login` | Log in or create a user by name |
| GET / POST | `/api/trips` | List or create trips |
| POST | `/api/join` | Join a trip with a code |
| GET | `/api/trips/{id}` | Trip details, balances, settle plan and prediction |
| POST | `/api/trips/{id}/expenses` | Add an expense |
| POST | `/api/trips/{id}/settle` | Record a settlement |
| POST | `/api/trips/{id}/remind` | Send reminders |
| POST | `/api/trips/{id}/chat` | Ask the chatbot |
| POST | `/api/trips/{id}/upi` | Parse a UPI CSV for a date window |
| GET | `/api/notifications` | List notifications |

## 🔮 Future Improvements

- Password or JWT login
- Receipt scanning with OCR
- Unequal splits (by percentage or amount)
- LLM powered chatbot and reminder messages
- Multi-currency support
- Export the settlement summary as a PDF

## 👩‍💻 Author

**Rini Sahu**: [github.com/rinisahu21](https://github.com/rinisahu21)
