# Items API: serverless REST API (Java 21)

Amazon API Gateway (REST API) → AWS Lambda (Java 21, SnapStart) → Amazon DynamoDB.
AWS SAM (Serverless Application Model) deploys all the resources.

## Endpoints

| Method | Path          | Action             | Success code |
|--------|---------------|--------------------|--------------|
| POST   | `/items`      | Create an item     | 201          |
| GET    | `/items`      | List items (`?limit=1..100`) | 200 |
| GET    | `/items/{id}` | Get one item       | 200          |
| PUT    | `/items/{id}` | Update an item     | 200          |
| DELETE | `/items/{id}` | Delete an item     | 204          |

Body for POST and PUT: `{"name": "Pen", "price": 2.5}`.
The API sends 400 for bad input and 404 if the item does not exist.

## Project files

| File | Purpose |
|------|---------|
| `template.yaml` | SAM template: DynamoDB table, REST API, Lambda function, IAM policy |
| `ItemHandler.java` | Lambda entry point. Routes the request and validates input. |
| `DynamoItemRepository.java` | DynamoDB access with the DynamoDB Enhanced Client |
| `ItemRepository.java` | Storage interface. Tests use an in-memory fake. |
| `Item.java` | Data model. Partition key is `id`. |

## Prerequisites

- Java 21 and Maven 3.9 or later.
- AWS CLI (Command Line Interface), configured with your credentials.
- AWS SAM CLI.
- Docker (only for local tests with `sam local`).

## Procedure: build and deploy

1. Build the project and run the unit tests:
   ```bash
   mvn clean package
   ```
2. Build the SAM application:
   ```bash
   sam build
   ```
3. Deploy the application. For the first deployment, use the guided mode:
   ```bash
   sam deploy --guided
   ```
4. When SAM asks "ItemFunction has no authentication. Is this okay?", type `y`.
5. Copy the `ApiUrl` value from the stack outputs.

## Procedure: test the API

1. Create an item:
   ```bash
   curl -X POST "$API_URL" -H "Content-Type: application/json" \
        -d '{"name":"Pen","price":2.5}'
   ```
2. List the items:
   ```bash
   curl "$API_URL"
   ```
3. Get, update, or delete one item. Replace `<id>` with the `id` from step 1:
   ```bash
   curl "$API_URL/<id>"
   curl -X PUT "$API_URL/<id>" -H "Content-Type: application/json" -d '{"name":"Pencil","price":1}'
   curl -X DELETE "$API_URL/<id>"
   ```

## Procedure: test locally

1. Start Docker.
2. Run one event through the function:
   ```bash
   sam local invoke ItemFunction -e events/create.json
   ```
   Note: this call uses the real DynamoDB table. Set `TABLE_NAME` with `--env-vars` if necessary.

## Procedure: delete the stack

1. Run this command to remove all resources:
   ```bash
   sam delete
   ```

## Production notes

- **Authentication:** the API is open. Add a Cognito authorizer, an IAM authorizer, or API keys before production use.
- **Scan:** `GET /items` uses a DynamoDB Scan. For large tables, use Query with a GSI (Global Secondary Index) and pagination.
- **Cold start:** SnapStart is on. The SDK client is created once per container.
- **Secrets:** do not put secrets in `template.yaml` or in the repository. Use AWS Secrets Manager or SSM (Systems Manager) Parameter Store.
