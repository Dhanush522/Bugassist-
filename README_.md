[comment]: # (You may find the following markdown cheat sheet useful: https://www.markdownguide.org/cheat-sheet/. You may also consider using an online Markdown editor such as StackEdit.) 

## Project title: *Smart Software Bug Tracking and Reporting Tool with Quality Scoring*

### Student name: *DHANUSH KOTHAKOTA*

### Student email: *dk375@student.le.ac.uk*

### Project description: 
*This project is about developing a web-based software bug tracking and reporting system as a prototype. 
The aim is to investigate whether using a structured bug reporting process and simple automated support 
can help improve the quality of bug reports and make bug triage easier for developers. 
In many software projects, bug reports are often submitted with missing details such as steps to
reproduce the issue, expected results, actual results, screenshots, or information about the 
user's environment. Because of this, developers may spend extra time trying to understand and 
reproduce the problem before they can fix it.

To help solve this problem, the system will provide a structured bug reporting form that guides
users when creating a report. The system will also calculate a Bug Report Quality Score based on the 
information provided, highlight missing details, identify possible duplicate reports, classify bug priority, 
and support developer assignment. In addition, it will include features for bug tracking, comments, 
searching, filtering, and viewing project statistics through a dashboard. 
The prototype will be developed using React for the frontend, Spring Boot for the backend, and
PostgreSQL for data storage.*

### List of requirements (objectives): 

[comment]: # (You can add as many additional bullet points as necessary by adding an additional hyphon symbol '-' at the end of each list) 

Essential:
- Users can register and log in.
- The system supports role-based access for reporters, developers, and administrators.
- Administrators can create and manage software projects.
- Users can submit structured bug reports for a selected project.
- A bug report includes title, description, steps to reproduce, expected result, actual result, environment details, severity, category, and optional screenshot evidence.
- The system validates bug reports to reduce missing or incomplete information.
- The system calculates a rule-based Bug Report Quality Score based on completeness factors such as title, description, steps to reproduce, expected result, actual result, environment details, screenshot evidence, and error context.
- The system shows missing information prompts before submission.
- Users can view and track the status of bugs they have submitted.
- Developers can view bug reports assigned to them.
- Developers can add comments to bug reports while investigating or fixing them.
- Developers or administrators can update bug status, such as Open, In Progress, Need More Information, Resolved, Closed, or Duplicate.
- The system can classify new bug reports into priority levels: Low, Medium, High, or Critical using an initial rule-based approach.
- Priority classification is based on explainable factors such as severity, reproducibility, environment impact, and workaround availability.
- The system can check whether a newly submitted bug may be a duplicate of an existing report using basic text similarity.
- Duplicate reports can be flagged and linked to the original bug report.
- Administrators can manually assign bugs to developers.
- The system can suggest a suitable developer using a simple rule-based approach based on bug category, developer skill, and current workload.
- Bugs can be searched and filtered by status, priority, project, assignee, category, or keyword.
- A dashboard shows basic statistics such as total bugs, open bugs, resolved bugs, duplicate bugs, bugs by priority, and average bug report quality score.



Desirable:
- The system can automatically capture environment details such as browser, operating system, screen size, and device type.
- The system can provide improvement suggestions when a bug report is weak or incomplete.
- Priority classification can show an explanation for why a priority level was selected.
- Developer assignment suggestions can show an explanation based on skill match, category match, and workload.
-The system can maintain an activity history showing status changes, priority changes, assignment changes, duplicate marking, and comments.
- Developers can request more information from reporters when a bug report is unclear.
- The dashboard can show additional statistics such as average resolution time, fix rate by priority, developer workload, missing information rate, duplicate rate, and bug trends over time.



Optional:
- Machine learning based priority classification using an online bug report dataset.
-More advanced duplicate detection using natural language processing or sentence similarity.
-AI-assisted bug report quality scoring for subjective fields such as title clarity, description quality, and reproducibility of steps.
- GitHub or GitLab issue integration.
- Email notifications for important bug updates.
- Users can reopen a bug if the issue is not fixed correctly.
- Export bug reports or dashboard statistics as PDF or CSV.
- Docker-based deployment.
- Cloud deployment.

## Evaluation Plan

The system will be evaluated by comparing a normal free-text bug reporting form with the structured
reporting form developed in this project. Participants will be asked to submit sample bug reports
using both methods. The results will be compared using measures such as bug report quality score, 
amount of missing information, completion rate, time taken for triage, and user feedback. 
This evaluation will help determine whether structured reporting and automated support can improve 
the quality of bug reports and reduce the effort required during bug triage.

## Repository Structure

- `frontend/` — React frontend application.
- `backend/` — Spring Boot backend REST API.
- `docs/` — project notes, diagrams, design decisions, and evaluation material.
- `README.md` — project title, description, and requirements.

## Information about this repository
This is the repository that you are going to use **individually** for developing your project. Please use the resources provided in the module to learn about **plagiarism** and how plagiarism awareness can foster your learning.

Regarding the use of this repository, once a feature (or part of it) is developed and **working** or parts of your system are integrated and **working**, define a commit and push it to the remote repository. You may find yourself making a commit after a productive hour of work (or even after 20 minutes!), for example. Choose commit message wisely and be concise.

Please choose the structure of the contents of this repository that suits the needs of your project but do indicate in this file where the main software artefacts are located.-