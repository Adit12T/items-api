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
`name`: 1 to 200 characters. `price`: 0 to 1,000,000.
The API sends 400 for bad input, 403 if the `x-api-key` header is missing or wrong, 404 if the item does not exist, and 429 if you send too many requests.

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
4. Copy the `ApiUrl` and `ApiKeyId` values from the stack outputs.
5. Get the API key value. Do not commit this value or put it in a public place:
   ```bash
   export API_KEY=$(aws apigateway get-api-key --api-key <ApiKeyId> --include-value --query value --output text)
   ```

## Procedure: test the API

1. Create an item:
   ```bash
   curl -X POST "$API_URL" -H "x-api-key: $API_KEY" -H "Content-Type: application/json" \
        -d '{"name":"Pen","price":2.5}'
   ```
2. List the items:
   ```bash
   curl -H "x-api-key: $API_KEY" "$API_URL"
   ```
3. Get, update, or delete one item. Replace `<id>` with the `id` from step 1:
   ```bash
   curl -H "x-api-key: $API_KEY" "$API_URL/<id>"
   curl -X PUT "$API_URL/<id>" -H "x-api-key: $API_KEY" -H "Content-Type: application/json" -d '{"name":"Pencil","price":1}'
   curl -X DELETE -H "x-api-key: $API_KEY" "$API_URL/<id>"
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

- **Access control:** every route needs an API key (`x-api-key` header). A usage plan limits each key to 10 requests per second (burst 20) and 10,000 requests per day. The stage has the same throttle. An API key identifies a client; it is not strong authentication. For real users, add a Cognito or IAM authorizer.
- **Input limits:** body at most 10,000 characters, `name` at most 200 characters, `price` 0 to 1,000,000. The server sets `id`, `createdAt` and `updatedAt`; the client cannot set them.
- **Data protection:** DynamoDB has encryption at rest and point-in-time recovery.
- **Scan:** `GET /items` uses a DynamoDB Scan. For large tables, use Query with a GSI (Global Secondary Index) and pagination.
- **Cold start:** SnapStart is on. The SDK client is created once per container.
- **Secrets:** do not put secrets in `template.yaml` or in the repository. Use AWS Secrets Manager or SSM (Systems Manager) Parameter Store.
