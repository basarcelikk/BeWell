# BeWell — Personal Health Tracker

BeWell is a web app that tracks daily health metrics, visualizes trends, and uses AI to summarize what changed from week to week.

**[Try BeWell](https://bewell-2618324845b6.herokuapp.com/)**

The live demo comes with sample data. Add your own check-in, see how it changes your weekly report, and click **Summarize this week** to generate an AI insight.

![BeWell dashboard showing step trends and an AI-generated weekly summary](docs/bewell-dashboard.png)

## Features

- Log and edit daily steps, sleep, water intake, weight, and resting heart rate.
- Browse past check-ins and view trends for each metric.
- Compare weekly averages and see how many days you reached your step goal.
- See the dates and number of records behind each weekly result.
- Generate a plain-English summary of weekly findings with Google Gemini.

## Tech stack

Java 21, Spring Boot, PostgreSQL, HTML, CSS, and JavaScript. 

## Project structure

- [Backend](src/main/java/io/github/basarcelikk/bewell) — Spring Boot API, weekly report calculations, and Gemini integration
- [Frontend](src/main/resources/static) — Dashboard, charts, and check-in form
- [Database schema](src/main/resources/schema.sql) — PostgreSQL tables for check-ins and AI usage
- [Screenshots](docs) — Dashboard preview
