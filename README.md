[comment]: # (You may find the following markdown cheat sheet useful: https://www.markdownguide.org/cheat-sheet/. You may also consider using an online Markdown editor such as StackEdit.) 

## Project title: *Smart Software Bug Tracking and Reporting Tool with Quality Scoring*

### Student name: *Dhanush Kothakota*

### Student email: *dk375@student.le.ac.uk*

### Project description: 
This project is about developing a web-based software bug tracking and reporting system as a prototype.
The aim is to investigate whether using a structured bug reporting process and simple automated support 
can help improve the quality of bug reports and make bug triage easier for developers.In many software projects, bug reports are often submitted with missing details such as steps to reproduce the issue, expected results, actual results, screenshots, or information about the user's environment. Because of this, developers may spend extra time trying to understand and reproduce the problem before they can fix it.
To help solve this problem, the system will provide a structured bug reporting form that guides users when 
creating a report. The system will also calculate a Bug Report Quality Score based on the information provided, 
highlight missing details, identify possible duplicate reports, classify bug priority, and support developer 
assignment. In addition, it will include features for bug tracking, comments, searching, filtering, and 
viewing project statistics through a dashboard. The prototype will be developed using React for the frontend,
Spring Boot for the backend, and PostgreSQL for data storage.

### List of requirements (objectives): 

[comment]: # (You can add as many additional bullet points as necessary by adding an additional hyphon symbol '-' at the end of each list) 

These requirements are divided into essential, desirable, optional requirements. 
Essential requirements are needed for the main prototype. 
Desirable requirements improve the quality and usefulness of the system.
 Optional requirements are stretch goals if the main system is stable. 

 Essential Requirements 

- User must be able to login and register securely. 

-The system will support three user roles: Reporter, Developer and Admin. 

-Reporter and Developers shall be able to submit bug report for a selected project.  

-Admin shall be able to create and manage software projects. 

-A bug report shall collect both general and technical details to help developers reproduce the issue. This includes title, description, expected result, actual result,browser,devicetype,steps to reproduce, logs, error messages, environment details and optional screenshot/file evidence. 

-The System should check the bug report before submission, and it must show the missing information message dialogue box with if important fields are empty. 

-The system will calculate a Bug Report Quality score based on how complete the report is. 

- Reporter must be able to view and track the status of bugs they submitted only. 

-The system shall provide search, filtering, and dashboard statistics such as total bugs, open bug, resolved bugs, duplicate bugs, bugs by priority and average quality score. 

-Developer shall be able to view assigned bugs, update bug status and adding comments to bug. 

-Admin shall be able to assign bugs to developer and mark duplicate bugs by linking them to original report. 

-The system must support simple rule-based triage, including priority classification, duplicate checking and developer suggestion. 

 Desirable Requirements 

-The system should have a Help Chat box in the Bug reporting form. The chat box should help user to write better bug report by adding useful details such as expected result, actual result, steps to reproduce, environment specifications, screenshots and error messages. 

-The system should keep an activity history for important actions such as status changes, comments, duplicate marking and assignments. 

-The system should provide more detailed dashboard statistics, such as average resolution time, fix rate by priority, developer workload, duplicate rate, and missing- information rate. 

-The system should explain why a quality score; priority level or developer suggestion was given. 

Optional Requirements 

-Machine-learning or advanced text analysis could be explored in future for priority classification or duplicate detection using an online bug report dataset. 

-GitHub or Gitlab issue integration could be added in future. 

-Screen recording, Docker deployment or cloud deployment could be added as future improvements. 

-Email notification and PDF/CSV export could be added in future. 


Evaluation Plan
The system will be evaluated by comparing a normal free-text bug reporting form with the structured
reporting form developed in this project. Participants will be asked to submit sample bug reports
using both methods. The results will be compared using measures such as bug report quality score,
amount of missing information, completion rate, time taken for triage, and user feedback.
This evaluation will help determine whether structured reporting and automated support can improve
the quality of bug reports and reduce the effort required during bug triage.
Repository Structure

frontend/ — React frontend application.
backend/ — Spring Boot backend REST API.
docs/ — project notes, diagrams, design decisions, and evaluation material.
README.md — project title, description, and requirements.

Information about this repository
This is the repository that you are going to use individually for developing your project. Please use the resources provided in the module to learn about plagiarism and how plagiarism awareness can foster your learning.
Regarding the use of this repository, once a feature (or part of it) is developed and working or parts of your system are integrated and working, define a commit and push it to the remote repository. You may find yourself making a commit after a productive hour of work (or even after 20 minutes!), for example. Choose commit message wisely and be concise.
Please choose the structure of the contents of this repository that suits the needs of your project but do indicate in this file where the main software artefacts are located.-